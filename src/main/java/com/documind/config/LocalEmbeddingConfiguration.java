package com.documind.config;

import com.documind.embedding.LocalHashEmbeddingModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the offline embedding adapter only when the local provider is selected.
 * The OpenAI auto-configuration supplies the production {@link EmbeddingModel} when
 * {@code documind.embedding.provider=openai} and an API key is configured.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "documind.embedding", name = "provider",
		havingValue = "local", matchIfMissing = true)
public class LocalEmbeddingConfiguration {

	@Bean
	public EmbeddingModel localHashEmbeddingModel(EmbeddingProperties properties) {
		return new LocalHashEmbeddingModel(properties.dimensions());
	}
}
