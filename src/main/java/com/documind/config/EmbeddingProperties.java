package com.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Locale;
import java.util.Set;

/**
 * Embedding provider and vector-space configuration.
 *
 * <p>The embedding dimension and the Qdrant collection are deliberately kept in
 * one configuration object. A vector collection has a fixed size, so changing
 * the model or dimension requires a new collection and a full reindex.</p>
 */
@ConfigurationProperties(prefix = "documind.embedding")
public record EmbeddingProperties(
		String provider,
		String model,
		int dimensions,
		int batchSize,
		String collectionName,
		String distanceMetric
) {

	private static final Set<String> SUPPORTED_PROVIDERS = Set.of("local", "openai", "ollama");
	private static final String LOCAL_MODEL = "documind-local-hash-v1";
	private static final String OPENAI_MODEL = "text-embedding-3-small";

	public EmbeddingProperties {
		String normalizedProvider = provider == null || provider.isBlank()
				? "local"
				: provider.trim().toLowerCase(Locale.ROOT);
		if (!SUPPORTED_PROVIDERS.contains(normalizedProvider)) {
			throw new IllegalArgumentException(
					"Unsupported documind.embedding.provider: " + provider
							+ ". Supported values: local, openai, ollama.");
		}
		provider = normalizedProvider;

		String defaultModel = switch (normalizedProvider) {
			case "openai" -> OPENAI_MODEL;
			case "ollama" -> "nomic-embed-text:latest";
			default -> LOCAL_MODEL;
		};
		int defaultDimensions = "ollama".equals(provider) ? 768 : 1_536;
		model = model == null || model.isBlank() ? defaultModel : model.trim();
		if (model.length() > 100) {
			throw new IllegalArgumentException("documind.embedding.model must be 100 characters or fewer.");
		}

		if (dimensions < 1) {
			throw new IllegalArgumentException("documind.embedding.dimensions must be positive.");
		}
		if (dimensions > 8_192) {
			throw new IllegalArgumentException("documind.embedding.dimensions is unreasonably large.");
		}
		if ("openai".equals(normalizedProvider) && dimensions > 3_072) {
			throw new IllegalArgumentException(
					"OpenAI embedding models support at most 3072 dimensions.");
		}
		if (batchSize < 1 || batchSize > 128) {
			throw new IllegalArgumentException("documind.embedding.batch-size must be between 1 and 128.");
		}

		boolean explicitCollection = collectionName != null && !collectionName.isBlank();
		String defaultCollection = "documind_chunks_" + normalizedProvider + "_v1";
		collectionName = explicitCollection ? collectionName.trim() : defaultCollection;
		if (!collectionName.matches("[A-Za-z0-9_-]+")) {
			throw new IllegalArgumentException(
					"documind.embedding.collection-name may contain only letters, digits, underscores, and hyphens.");
		}
		if (collectionName.length() > 200) {
			throw new IllegalArgumentException("documind.embedding.collection-name is too long.");
		}
		if (defaultCollection.equals(collectionName)
				&& (!defaultModel.equals(model) || dimensions != defaultDimensions)) {
			throw new IllegalArgumentException(
					"Changing the embedding model or dimension requires a new "
							+ "documind.embedding.collection-name different from the default '"
							+ defaultCollection + "'. A Qdrant collection has a fixed vector size "
							+ "and must never be reused for a different vector space.");
		}

		String normalizedDistance = distanceMetric == null || distanceMetric.isBlank()
				? "COSINE"
				: distanceMetric.trim().toUpperCase(Locale.ROOT);
		if (!"COSINE".equals(normalizedDistance)) {
			throw new IllegalArgumentException(
					"Phase 3 requires COSINE distance so embedding similarity is not silently reinterpreted.");
		}
		distanceMetric = normalizedDistance;
	}

	/**
	 * Identity of the vector space. Vectors from different values must never be mixed.
	 */
	public String embeddingSpace() {
		return provider + ":" + model + ":" + dimensions;
	}
}
