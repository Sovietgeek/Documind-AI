package com.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Retrieval defaults and limits.
 *
 * <p>{@code similarity-threshold} is a cosine-similarity floor in the range [0, 1].
 * Qdrant returns higher scores for more similar vectors. The threshold is applied by
 * Qdrant, so results below it never leave the vector database.</p>
 */
@ConfigurationProperties(prefix = "documind.retrieval")
public record RetrievalProperties(
		int topK,
		int maxTopK,
		double similarityThreshold,
		int maxQueryLength
) {

	public RetrievalProperties {
		if (topK < 1) {
			throw new IllegalArgumentException("documind.retrieval.top-k must be positive.");
		}
		if (maxTopK < topK || maxTopK > 100) {
			throw new IllegalArgumentException(
					"documind.retrieval.max-top-k must be at least top-k and at most 100.");
		}
		if (similarityThreshold < 0.0 || similarityThreshold > 1.0) {
			throw new IllegalArgumentException(
					"documind.retrieval.similarity-threshold must be between 0.0 and 1.0.");
		}
		if (maxQueryLength < 1 || maxQueryLength > 10_000) {
			throw new IllegalArgumentException(
					"documind.retrieval.max-query-length must be between 1 and 10000.");
		}
	}
}
