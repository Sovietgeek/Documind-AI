package com.documind.vector;

import com.documind.config.EmbeddingProperties;
import com.documind.config.QdrantProperties;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Collections.CollectionInfo;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.PayloadSchemaType;
import io.qdrant.client.grpc.Collections.VectorParams;
import io.qdrant.client.grpc.Collections.VectorsConfig;
import io.qdrant.client.grpc.Points.WriteOrderingType;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ExecutionException;

/**
 * Creates the Qdrant collection on first use and refuses to reuse an incompatible one.
 *
 * <p>A Qdrant collection has a fixed vector size and distance. If the configured
 * embedding model or dimension changes, the old collection cannot be reused: a new
 * collection name and a full reindex are required. Failing startup is deliberate,
 * because silently writing a 1536-dimension vector into a 3072-dimension collection
 * (or vice versa) would make every similarity score meaningless.</p>
 */
@Component
public class QdrantCollectionManager {

	private static final Logger log = LoggerFactory.getLogger(QdrantCollectionManager.class);

	private final QdrantClient qdrantClient;
	private final EmbeddingProperties embeddingProperties;
	private final QdrantProperties qdrantProperties;

	private volatile boolean ready;

	public QdrantCollectionManager(QdrantClient qdrantClient,
			EmbeddingProperties embeddingProperties,
			QdrantProperties qdrantProperties) {
		this.qdrantClient = qdrantClient;
		this.embeddingProperties = embeddingProperties;
		this.qdrantProperties = qdrantProperties;
	}

	@PostConstruct
	public void initialize() {
		String collection = embeddingProperties.collectionName();
		try {
			boolean exists = qdrantClient
					.collectionExistsAsync(collection, qdrantProperties.timeout())
					.get();

			if (!exists) {
				if (!qdrantProperties.initializeSchema()) {
					throw new IllegalStateException(
							"Qdrant collection '" + collection + "' does not exist and "
									+ "documind.qdrant.initialize-schema=false. Create the collection "
									+ "with size " + embeddingProperties.dimensions()
									+ " and distance COSINE, or enable initialization.");
				}
				createCollection(collection);
				createPayloadIndexes(collection, Set.of());
			}
			else {
				CollectionInfo info = qdrantClient
						.getCollectionInfoAsync(collection, qdrantProperties.timeout())
						.get();
				validateExistingCollection(collection, info);
				createPayloadIndexes(collection, info.getPayloadSchemaMap().keySet());
				log.info("Qdrant collection '{}' is ready: size={}, distance=COSINE, points={}",
						collection, embeddingProperties.dimensions(), info.getPointsCount());
			}

			this.ready = true;
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(
					"Interrupted while initializing Qdrant collection '" + collection + "'.", exception);
		}
		catch (ExecutionException exception) {
			throw new IllegalStateException(
					"Could not initialize Qdrant collection '" + collection + "' at "
							+ qdrantProperties.endpoint() + ". Is Qdrant running? "
							+ "Start it with: docker compose up -d qdrant",
					rootCause(exception));
		}
	}

	private void createCollection(String collection)
			throws InterruptedException, ExecutionException {
		VectorParams vectorParams = VectorParams.newBuilder()
				.setSize(embeddingProperties.dimensions())
				.setDistance(Distance.Cosine)
				.build();
		qdrantClient.createCollectionAsync(collection, vectorParams, qdrantProperties.timeout())
				.get();
		log.info("Created Qdrant collection '{}' with size={} and distance=COSINE",
				collection, embeddingProperties.dimensions());
	}

	private void validateExistingCollection(String collection, CollectionInfo info) {
		VectorsConfig vectorsConfig = info.getConfig().getParams().getVectorsConfig();
		if (!vectorsConfig.hasParams()) {
			throw new IllegalStateException(
					"Qdrant collection '" + collection + "' uses named vectors. DocuMind "
							+ "requires a single unnamed vector of size "
							+ embeddingProperties.dimensions() + ".");
		}

		VectorParams params = vectorsConfig.getParams();
		if (params.getSize() != embeddingProperties.dimensions()) {
			throw new IllegalStateException(
					"Qdrant collection '" + collection + "' has vector size "
							+ params.getSize() + " but documind.embedding.dimensions="
							+ embeddingProperties.dimensions() + ". A collection cannot be "
							+ "resized in place. Use a new documind.embedding.collection-name "
							+ "and reindex all documents.");
		}
		if (params.getDistance() != Distance.Cosine) {
			throw new IllegalStateException(
					"Qdrant collection '" + collection + "' uses distance " + params.getDistance()
							+ " but DocuMind requires COSINE. Use a new collection name and "
							+ "reindex all documents.");
		}
	}

	private void createPayloadIndexes(String collection, Set<String> existingFields) {
		if (!qdrantProperties.createPayloadIndexes()) {
			log.warn("Qdrant payload index creation is disabled for collection '{}'. "
					+ "Filtered retrieval still works but may be slower.", collection);
			return;
		}
		// Spring AI writes Long metadata as strings, so these IDs are filtered and
		// indexed as keywords. See VectorMetadata#toAiDocument.
		createPayloadIndex(collection, existingFields, "userId", PayloadSchemaType.Keyword);
		createPayloadIndex(collection, existingFields, "documentId", PayloadSchemaType.Keyword);
		createPayloadIndex(collection, existingFields, "embeddingSpace", PayloadSchemaType.Keyword);
	}

	private void createPayloadIndex(String collection, Set<String> existingFields,
			String fieldName, PayloadSchemaType schemaType) {
		if (existingFields.contains(fieldName)) {
			return;
		}
		try {
			qdrantClient.createPayloadIndexAsync(collection, fieldName, schemaType,
					null, true, (WriteOrderingType) null, qdrantProperties.timeout())
					.get();
			log.info("Created Qdrant payload index '{}' ({}) on collection '{}'",
					fieldName, schemaType, collection);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(
					"Interrupted while creating the Qdrant payload index '" + fieldName + "'.",
					exception);
		}
		catch (ExecutionException exception) {
			// Payload indexes are an optimization. Another instance may have created the
			// same index concurrently, so do not make startup depend on this succeeding.
			log.warn("Could not create Qdrant payload index '{}' on collection '{}': {}",
					fieldName, collection, rootCause(exception).getMessage());
		}
	}

	private Throwable rootCause(ExecutionException exception) {
		return exception.getCause() == null ? exception : exception.getCause();
	}

	public boolean isReady() {
		return ready;
	}

	public String collectionName() {
		return embeddingProperties.collectionName();
	}

	public int dimensions() {
		return embeddingProperties.dimensions();
	}
}
