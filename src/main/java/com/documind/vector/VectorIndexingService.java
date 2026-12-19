package com.documind.vector;

import com.documind.config.EmbeddingProperties;
import com.documind.config.QdrantProperties;
import com.documind.entity.Document;
import com.documind.entity.DocumentChunk;
import com.documind.entity.DocumentChunkEmbedding;
import com.documind.exception.ApiException;
import com.documind.exception.DocumentNotIndexableException;
import com.documind.exception.EmbeddingSpaceMismatchException;
import com.documind.exception.VectorIndexingException;
import com.documind.exception.VectorSearchException;
import com.documind.exception.VectorStoreUnavailableException;
import com.documind.repository.DocumentRepository;
import com.documind.util.VectorCodec;
import io.qdrant.client.ConditionFactory;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Common.Filter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * Writes the vectors staged in MySQL into Qdrant without calling the embedding provider
 * again.
 *
 * <p>Every chunk already has a stable UUID and an encoded vector. Indexing deletes the
 * document's existing points first, then upserts the same IDs in bounded batches. A
 * retry therefore replaces points instead of creating duplicates, and a crash cannot
 * leave two copies of the same chunk.</p>
 */
@Service
public class VectorIndexingService {

	private static final Logger log = LoggerFactory.getLogger(VectorIndexingService.class);

	private static final String SAFE_FAILURE_MESSAGE =
			"Vector indexing failed. Reindex the document to retry.";

	private final VectorStore vectorStore;
	private final QdrantClient qdrantClient;
	private final DocumentRepository documentRepository;
	private final DocumentIndexingSourceLoader sourceLoader;
	private final EmbeddingProperties embeddingProperties;
	private final QdrantProperties qdrantProperties;
	private final QdrantCollectionManager collectionManager;

	public VectorIndexingService(VectorStore vectorStore,
			QdrantClient qdrantClient,
			DocumentRepository documentRepository,
			DocumentIndexingSourceLoader sourceLoader,
			EmbeddingProperties embeddingProperties,
			QdrantProperties qdrantProperties,
			QdrantCollectionManager collectionManager) {
		this.vectorStore = vectorStore;
		this.qdrantClient = qdrantClient;
		this.documentRepository = documentRepository;
		this.sourceLoader = sourceLoader;
		this.embeddingProperties = embeddingProperties;
		this.qdrantProperties = qdrantProperties;
		this.collectionManager = collectionManager;
	}

	/**
	 * Indexes a document that already has chunks and embeddings in memory.
	 */
	public void indexDocument(Document document) {
		try {
			IndexingPlan plan = planFrom(document);
			index(plan);
			markIndexed(document.getId());
		}
		catch (RuntimeException exception) {
			log.error("Vector indexing failed for document {}", document.getId(), exception);
			markFailed(document.getId());
			throw translate(exception, document.getId());
		}
	}

	/**
	 * Reloads a document in a short read-only transaction, then indexes it outside any
	 * database transaction.
	 */
	public synchronized void reindex(Long documentId, Long ownerId) {
		Document document = sourceLoader.load(documentId, ownerId);
		indexDocument(document);
	}

	/**
	 * Builds the exact Qdrant payload and precomputed vector for every chunk.
	 */
	public IndexingPlan planFrom(Document document) {
		List<DocumentChunk> chunks = document.getChunks();
		if (chunks == null || chunks.isEmpty()) {
			throw new DocumentNotIndexableException(document.getId(),
					"the document has no stored chunks.");
		}

		List<EmbeddedDocument> entries = new ArrayList<>(chunks.size());
		for (DocumentChunk chunk : chunks) {
			DocumentChunkEmbedding embedding = chunk.getEmbedding();
			if (embedding == null) {
				throw new EmbeddingSpaceMismatchException(document.getId(),
						"Chunk " + chunk.getId() + " has no stored embedding.");
			}
			validateEmbeddingSpace(document, embedding);
			float[] vector = VectorCodec.fromBytes(embedding.getVector());
			if (vector.length != embeddingProperties.dimensions()) {
				throw new EmbeddingSpaceMismatchException(document.getId(),
						"Chunk " + chunk.getId() + " has " + vector.length
								+ " dimensions but the active embedding space requires "
								+ embeddingProperties.dimensions() + ".");
			}
			entries.add(new EmbeddedDocument(VectorMetadata.from(chunk).toAiDocument(), vector));
		}
		return new IndexingPlan(document.getId(), document.getOwner().getId(),
				document.getOriginalFilename(), List.copyOf(entries));
	}

	/**
	 * Deletes stale points for this document and upserts the current chunk vectors.
	 */
	public IndexingResult index(IndexingPlan plan) {
		long startedAt = System.nanoTime();
		try {
			vectorStore.delete(documentFilter(plan.documentId(), plan.userId()));

			int batchSize = qdrantProperties.upsertBatchSize();
			for (int start = 0; start < plan.entries().size(); start += batchSize) {
				int end = Math.min(start + batchSize, plan.entries().size());
				vectorStore.upsert(plan.entries().subList(start, end));
			}

			long durationMillis = (System.nanoTime() - startedAt) / 1_000_000;
			log.info("Indexed {} chunks for document {} into Qdrant collection '{}' in {} ms",
					plan.entries().size(), plan.documentId(), collectionManager.collectionName(),
					durationMillis);
			return new IndexingResult(plan.documentId(), plan.entries().size(),
					collectionManager.collectionName(), durationMillis);
		}
		catch (RuntimeException exception) {
			cleanupQuietly(plan);
			throw exception;
		}
	}

	/**
	 * Counts the points currently stored for one document and owner.
	 */
	public long countPoints(Long documentId, Long userId) {
		Filter filter = Filter.newBuilder()
				.addMust(ConditionFactory.matchKeyword("userId", userId.toString()))
				.addMust(ConditionFactory.matchKeyword("documentId", documentId.toString()))
				.build();
		try {
			return qdrantClient.countAsync(collectionManager.collectionName(), filter, true,
					qdrantProperties.timeout()).get();
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new VectorStoreUnavailableException(exception);
		}
		catch (ExecutionException exception) {
			Throwable cause = exception.getCause() == null ? exception : exception.getCause();
			if (VectorStoreFailures.isUnavailable(cause)) {
				throw new VectorStoreUnavailableException(cause);
			}
			throw new VectorSearchException(cause);
		}
	}

	public String collectionName() {
		return collectionManager.collectionName();
	}

	private void validateEmbeddingSpace(Document document, DocumentChunkEmbedding embedding) {
		boolean sameSpace = embeddingProperties.provider().equals(embedding.getProvider())
				&& embeddingProperties.model().equals(embedding.getModel())
				&& embeddingProperties.dimensions() == embedding.getDimensions();
		if (!sameSpace) {
			throw new EmbeddingSpaceMismatchException(document.getId(),
					"Document " + document.getId() + " contains vectors from "
							+ embedding.getProvider() + ":" + embedding.getModel() + ":"
							+ embedding.getDimensions() + " but the active embedding space is "
							+ embeddingProperties.embeddingSpace()
							+ ". Re-embed the document before indexing.");
		}
	}

	public synchronized void removePoints(long documentId, long ownerId) {
		vectorStore.delete(documentFilter(documentId, ownerId));
	}

	private org.springframework.ai.vectorstore.filter.Filter.Expression documentFilter(
			Long documentId, Long userId) {
		FilterExpressionBuilder builder = new FilterExpressionBuilder();
		return builder.and(builder.eq("userId", userId.toString()),
				builder.eq("documentId", documentId.toString())).build();
	}

	private void markIndexed(Long documentId) {
		Document document = documentRepository.findById(documentId)
				.orElseThrow(() -> new IllegalStateException(
						"Document " + documentId + " disappeared before it could be marked indexed."));
		document.markIndexed();
		documentRepository.saveAndFlush(document);
	}

	private void markFailed(Long documentId) {
		try {
			documentRepository.findById(documentId).ifPresent(document -> {
				document.markFailed(SAFE_FAILURE_MESSAGE);
				documentRepository.saveAndFlush(document);
			});
		}
		catch (RuntimeException exception) {
			log.error("Could not mark document {} as FAILED", documentId, exception);
		}
	}

	private void cleanupQuietly(IndexingPlan plan) {
		try {
			vectorStore.delete(documentFilter(plan.documentId(), plan.userId()));
		}
		catch (RuntimeException cleanupFailure) {
			log.warn("Could not clean up Qdrant points for document {} after an indexing failure",
					plan.documentId(), cleanupFailure);
		}
	}

	private RuntimeException translate(RuntimeException exception, Long documentId) {
		if (exception instanceof VectorStoreUnavailableException unavailable) {
			return new VectorStoreUnavailableException(documentId, unavailable);
		}
		if (exception instanceof ApiException apiException) {
			return apiException;
		}
		if (VectorStoreFailures.isUnavailable(exception)) {
			return new VectorStoreUnavailableException(documentId, exception);
		}
		return new VectorIndexingException(documentId, exception);
	}

	/**
	 * One document's ready-to-write vectors and payload.
	 */
	public record IndexingPlan(
			Long documentId,
			Long userId,
			String filename,
			List<EmbeddedDocument> entries
	) {
		public IndexingPlan {
			entries = List.copyOf(entries);
		}
	}

	/**
	 * Summary of a successful Qdrant write.
	 */
	public record IndexingResult(
			Long documentId,
			int pointCount,
			String collection,
			long durationMillis
	) {
	}
}
