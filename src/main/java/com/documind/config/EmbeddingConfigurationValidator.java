package com.documind.config;

import com.documind.embedding.LocalHashEmbeddingModel;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Fails startup when the selected provider, model, dimension, and collection do not
 * describe one consistent vector space.
 *
 * <p>Mixing vectors from different embedding models in one Qdrant collection produces
 * meaningless similarity scores. The application therefore refuses to start rather
 * than discovering the mismatch after documents have been indexed.</p>
 */
@Component
public class EmbeddingConfigurationValidator {

	private static final Logger log = LoggerFactory.getLogger(EmbeddingConfigurationValidator.class);

	private static final String LOCAL_MODEL = "documind-local-hash-v1";

	private final EmbeddingProperties properties;
	private final EmbeddingModel embeddingModel;
	private final Environment environment;

	public EmbeddingConfigurationValidator(EmbeddingProperties properties,
			EmbeddingModel embeddingModel, Environment environment) {
		this.properties = properties;
		this.embeddingModel = embeddingModel;
		this.environment = environment;
	}

	@PostConstruct
	void validate() {
		String springAiProvider = environment.getProperty("spring.ai.model.embedding");
		if (springAiProvider != null && !springAiProvider.isBlank()
				&& !properties.provider().equalsIgnoreCase(springAiProvider.trim())) {
			throw new IllegalStateException(
					"Embedding provider mismatch: documind.embedding.provider=" + properties.provider()
							+ " but spring.ai.model.embedding=" + springAiProvider
							+ ". Both must select the same provider.");
		}

		switch (properties.provider()) {
			case "local" -> validateLocalProvider();
			case "ollama" -> validateOllamaProvider();
			case "openai" -> validateOpenAiProvider();
			default -> throw new IllegalStateException("Unsupported embedding provider");
		}
	}

	private void validateOllamaProvider() {
		String model = environment.getProperty("spring.ai.ollama.embedding.model");
		if (!(embeddingModel instanceof OllamaEmbeddingModel) || !properties.model().equals(model)) {
			throw new IllegalStateException("Ollama model must match the configured embedding space.");
		}
	}

	private void validateLocalProvider() {
		if (!(embeddingModel instanceof LocalHashEmbeddingModel)) {
			throw new IllegalStateException(
					"documind.embedding.provider=local requires the local hash EmbeddingModel, but found "
							+ embeddingModel.getClass().getName() + ".");
		}
		if (!LOCAL_MODEL.equals(properties.model())) {
			throw new IllegalStateException(
					"documind.embedding.provider=local requires documind.embedding.model="
							+ LOCAL_MODEL + " so stored vectors are not mislabeled as another model.");
		}
		if (embeddingModel.dimensions() != properties.dimensions()) {
			throw new IllegalStateException(
					"Local embedding dimension mismatch: configured " + properties.dimensions()
							+ " but the model produces " + embeddingModel.dimensions() + ".");
		}
		log.warn("Using the offline local hash embedding provider (model={}, dimensions={}). "
						+ "These vectors are deterministic but NOT semantic. Use the 'openai' profile "
						+ "for production-quality retrieval.",
				properties.model(), properties.dimensions());
	}

	private void validateOpenAiProvider() {
		if (!(embeddingModel instanceof OpenAiEmbeddingModel)) {
			throw new IllegalStateException(
					"documind.embedding.provider=openai requires OpenAiEmbeddingModel, but found "
							+ embeddingModel.getClass().getName() + ".");
		}

		String apiKey = environment.getProperty("spring.ai.openai.api-key");
		if (apiKey == null || apiKey.isBlank()) {
			throw new IllegalStateException(
					"documind.embedding.provider=openai requires OPENAI_API_KEY (or "
							+ "spring.ai.openai.api-key) to be set.");
		}

		String openAiModel = environment.getProperty("spring.ai.openai.embedding.model");
		if (openAiModel != null && !openAiModel.isBlank()
				&& !properties.model().equals(openAiModel.trim())) {
			throw new IllegalStateException(
					"Embedding model mismatch: documind.embedding.model=" + properties.model()
							+ " but spring.ai.openai.embedding.model=" + openAiModel
							+ ". Both must name the same model.");
		}

		String openAiDimensions = environment.getProperty("spring.ai.openai.embedding.dimensions");
		if (openAiDimensions != null && !openAiDimensions.isBlank()) {
			int dimensions;
			try {
				dimensions = Integer.parseInt(openAiDimensions.trim());
			}
			catch (NumberFormatException exception) {
				throw new IllegalStateException(
						"spring.ai.openai.embedding.dimensions must be an integer.", exception);
			}
			if (dimensions != properties.dimensions()) {
				throw new IllegalStateException(
						"Embedding dimension mismatch: documind.embedding.dimensions="
								+ properties.dimensions() + " but spring.ai.openai.embedding.dimensions="
								+ dimensions + ". The Qdrant collection size must match exactly.");
			}
		}
	}
}
