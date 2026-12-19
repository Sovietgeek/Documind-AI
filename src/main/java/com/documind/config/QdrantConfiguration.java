package com.documind.config;

import io.micrometer.observation.ObservationRegistry;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.TokenCountBatchingStrategy;
import org.springframework.ai.vectorstore.observation.VectorStoreObservationConvention;
import org.springframework.ai.vectorstore.qdrant.QdrantVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Explicit Qdrant client and Spring AI {@link QdrantVectorStore} wiring.
 *
 * <p>The collection name and vector size come from {@link EmbeddingProperties}, so the
 * vector store and the startup validator always agree. Schema creation is handled by
 * {@code QdrantCollectionManager}, which validates an existing collection instead of
 * silently reusing one with a different vector size or distance.</p>
 */
@Configuration(proxyBeanMethods = false)
public class QdrantConfiguration {

	@Bean
	public QdrantClient qdrantClient(QdrantProperties properties) {
		QdrantGrpcClient.Builder builder = QdrantGrpcClient.newBuilder(
				properties.host(), properties.port(), properties.useTls());
		if (properties.normalizedApiKey() != null) {
			builder.withApiKey(properties.normalizedApiKey());
		}
		return new QdrantClient(builder.build());
	}

	@Bean
	public QdrantVectorStore vectorStore(QdrantClient qdrantClient,
			EmbeddingModel embeddingModel,
			EmbeddingProperties embeddingProperties,
			ObjectProvider<ObservationRegistry> observationRegistry,
			ObjectProvider<VectorStoreObservationConvention> observationConvention) {
		BatchingStrategy batchingStrategy = new TokenCountBatchingStrategy();
		return QdrantVectorStore.builder(qdrantClient, embeddingModel)
				.collectionName(embeddingProperties.collectionName())
				.contentFieldName("doc_content")
				.dimensions(embeddingProperties.dimensions())
				// The collection manager creates and validates the collection first.
				.initializeSchema(false)
				.observationRegistry(observationRegistry.getIfUnique(() -> ObservationRegistry.NOOP))
				.customObservationConvention(observationConvention.getIfAvailable())
				.batchingStrategy(batchingStrategy)
				.build();
	}
}
