package com.documind.retrieval;

import com.documind.config.RetrievalProperties;
import com.documind.dto.RetrievalResponse;
import com.documind.dto.RetrievedChunkResponse;
import com.documind.embedding.EmbeddingService;
import com.documind.entity.DocumentStatus;
import com.documind.entity.User;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.DocumentNotFoundException;
import com.documind.exception.DocumentNotIndexedException;
import com.documind.exception.InvalidRequestException;
import com.documind.exception.VectorSearchException;
import com.documind.exception.VectorStoreUnavailableException;
import com.documind.repository.DocumentRepository;
import com.documind.security.CurrentUserProvider;
import com.documind.vector.VectorStoreFailures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Embedding-based retrieval over the Qdrant chunk index.
 *
 * <p>The query is embedded with the same provider that embedded the chunks, then
 * searched with a mandatory {@code userId} filter and an optional {@code documentId}
 * filter. The user ID always comes from the current-user provider, never from a request
 * parameter, so a caller cannot search another tenant's documents.</p>
 */
@Service
public class RetrievalService {

	private static final Logger log = LoggerFactory.getLogger(RetrievalService.class);

	private final VectorStore vectorStore;
	private final EmbeddingService embeddingService;
	private final RetrievalProperties properties;
	private final CurrentUserProvider currentUserProvider;
	private final DocumentRepository documentRepository;

	public RetrievalService(VectorStore vectorStore,
			EmbeddingService embeddingService,
			RetrievalProperties properties,
			CurrentUserProvider currentUserProvider,
			DocumentRepository documentRepository) {
		this.vectorStore = vectorStore;
		this.embeddingService = embeddingService;
		this.properties = properties;
		this.currentUserProvider = currentUserProvider;
		this.documentRepository = documentRepository;
	}

	public RetrievalResponse search(String query, Long documentId, Integer topK) {
		String normalizedQuery = normalizeQuery(query);
		int resolvedTopK = resolveTopK(topK);
		User owner = currentUserProvider.currentUser();

		if (documentId != null) {
			com.documind.entity.Document document = documentRepository
					.findByIdAndOwnerId(documentId, owner.getId())
					.orElseThrow(() -> new DocumentNotFoundException(documentId));
			if (document.getStatus() != DocumentStatus.INDEXED) {
				throw new DocumentNotIndexedException(documentId, document.getStatus());
			}
		}

		float[] queryEmbedding = embeddingService.embedQuery(normalizedQuery);
		SearchRequest request = SearchRequest.builder()
				.query(normalizedQuery)
				.topK(resolvedTopK)
				.similarityThreshold(properties.similarityThreshold())
				.filterExpression(filter(owner.getId(), documentId))
				.build();

		List<Document> results;
		try {
			results = vectorStore.similaritySearch(queryEmbedding, request);
		}
		catch (RuntimeException exception) {
			log.error("Vector search failed: queryLength={}, documentId={}, topK={}",
					normalizedQuery.length(), documentId, resolvedTopK, exception);
			if (VectorStoreFailures.isUnavailable(exception)) {
				throw new VectorStoreUnavailableException(exception);
			}
			throw new VectorSearchException(exception);
		}

		List<RetrievedChunkResponse> chunks = new ArrayList<>(results.size());
		int rank = 1;
		for (Document result : results) {
			// Global search may encounter a point awaiting asynchronous deletion.
			Long hitId = asLong(result.getMetadata().get("documentId"));
			if (documentId == null && (hitId == null || !documentRepository.existsByIdAndOwnerId(hitId, owner.getId()))) {
				continue;
			}
			chunks.add(toResponse(result, rank++));
		}

		return new RetrievalResponse(
				normalizedQuery,
				documentId,
				resolvedTopK,
				properties.similarityThreshold(),
				chunks.size(),
				List.copyOf(chunks));
	}

	private String normalizeQuery(String query) {
		if (query == null || query.isBlank()) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_SEARCH_QUERY,
					"The search query must not be blank.");
		}
		String normalized = query.strip();
		if (normalized.length() > properties.maxQueryLength()) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_SEARCH_QUERY,
					"The search query must be at most " + properties.maxQueryLength()
							+ " characters.");
		}
		return normalized;
	}

	private int resolveTopK(Integer topK) {
		int resolved = topK == null ? properties.topK() : topK;
		if (resolved < 1 || resolved > properties.maxTopK()) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_TOP_K,
					"topK must be between 1 and " + properties.maxTopK() + ".");
		}
		return resolved;
	}

	private Filter.Expression filter(Long userId, Long documentId) {
		FilterExpressionBuilder builder = new FilterExpressionBuilder();
		FilterExpressionBuilder.Op filter = builder.eq("userId", userId.toString());
		if (documentId != null) {
			filter = builder.and(filter, builder.eq("documentId", documentId.toString()));
		}
		return filter.build();
	}

	private RetrievedChunkResponse toResponse(Document result, int rank) {
		Map<String, Object> metadata = result.getMetadata();
		double score = result.getScore() == null ? 0.0 : result.getScore();
		return new RetrievedChunkResponse(
				rank,
				result.getId(),
				asLong(metadata.get("documentId")),
				asLong(metadata.get("chunkId")),
				asInt(metadata.get("chunkIndex")),
				asInt(metadata.get("pageNumber")),
				asString(metadata.get("filename")),
				result.getText(),
				round(score),
				round(1.0 - score),
				asInt(metadata.get("tokenCount")),
				asString(metadata.get("contentHash")),
				asString(metadata.get("embeddingSpace")));
	}

	private Long asLong(Object value) {
		if (value instanceof Number number) {
			return number.longValue();
		}
		if (value instanceof String text) {
			try {
				return Long.parseLong(text);
			}
			catch (NumberFormatException ignored) {
				return null;
			}
		}
		return null;
	}

	private int asInt(Object value) {
		Long number = asLong(value);
		return number == null ? 0 : Math.toIntExact(number);
	}

	private String asString(Object value) {
		return value == null ? null : value.toString();
	}

	private double round(double value) {
		return Math.round(value * 1_000_000.0) / 1_000_000.0;
	}
}
