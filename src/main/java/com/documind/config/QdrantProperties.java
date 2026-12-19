package com.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Qdrant connection and indexing configuration.
 *
 * <p>The collection name and vector size are not duplicated here: they belong to
 * {@link EmbeddingProperties}, because a collection is only valid for one embedding
 * space. This record only describes how to reach Qdrant and how to write to it.</p>
 */
@ConfigurationProperties(prefix = "documind.qdrant")
public record QdrantProperties(
		String host,
		int port,
		boolean useTls,
		String apiKey,
		int timeoutSeconds,
		int upsertBatchSize,
		boolean initializeSchema,
		boolean createPayloadIndexes
) {

	public QdrantProperties {
		host = host == null || host.isBlank() ? "localhost" : host.trim();
		if (port < 1 || port > 65_535) {
			throw new IllegalArgumentException("documind.qdrant.port must be between 1 and 65535.");
		}
		apiKey = apiKey == null || apiKey.isBlank() ? null : apiKey.trim();
		if (timeoutSeconds < 1 || timeoutSeconds > 60) {
			throw new IllegalArgumentException(
					"documind.qdrant.timeout-seconds must be between 1 and 60.");
		}
		if (upsertBatchSize < 1 || upsertBatchSize > 512) {
			throw new IllegalArgumentException(
					"documind.qdrant.upsert-batch-size must be between 1 and 512.");
		}
	}

	public Duration timeout() {
		return Duration.ofSeconds(timeoutSeconds);
	}

	/**
	 * Human-readable endpoint for logs and errors.
	 */
	public String endpoint() {
		return (useTls ? "https" : "http") + "://" + host + ":" + port;
	}

	/**
	 * Normalized API key or {@code null} when authentication is disabled.
	 */
	public String normalizedApiKey() {
		return apiKey;
	}
}
