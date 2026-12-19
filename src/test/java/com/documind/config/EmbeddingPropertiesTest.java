package com.documind.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmbeddingPropertiesTest {

	@Test
	void defaultsToALocalOfflineVectorSpace() {
		EmbeddingProperties properties = new EmbeddingProperties(
				null, null, 1536, 16, null, null);

		assertThat(properties.provider()).isEqualTo("local");
		assertThat(properties.model()).isEqualTo("documind-local-hash-v1");
		assertThat(properties.collectionName()).isEqualTo("documind_chunks_local_v1");
		assertThat(properties.distanceMetric()).isEqualTo("COSINE");
		assertThat(properties.embeddingSpace())
				.isEqualTo("local:documind-local-hash-v1:1536");
	}

	@Test
	void defaultsToThePinnedOpenAiModelAndCollection() {
		EmbeddingProperties properties = new EmbeddingProperties(
				"openai", null, 1536, 16, null, "cosine");

		assertThat(properties.provider()).isEqualTo("openai");
		assertThat(properties.model()).isEqualTo("text-embedding-3-small");
		assertThat(properties.collectionName()).isEqualTo("documind_chunks_openai_v1");
		assertThat(properties.embeddingSpace())
				.isEqualTo("openai:text-embedding-3-small:1536");
	}

	@Test
	void requiresANewCollectionWhenModelOrDimensionChanges() {
		assertThatThrownBy(() -> new EmbeddingProperties(
				"openai", "text-embedding-3-large", 3072, 16, null, "COSINE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("collection-name");

		assertThatThrownBy(() -> new EmbeddingProperties(
				"openai", null, 1_024, 16, "documind_chunks_openai_v1", "COSINE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("fixed vector size");

		EmbeddingProperties explicit = new EmbeddingProperties(
				"openai", "text-embedding-3-large", 3072, 16,
				"documind_chunks_openai_large_v1", "COSINE");
		assertThat(explicit.collectionName()).isEqualTo("documind_chunks_openai_large_v1");
		assertThat(explicit.embeddingSpace())
				.isEqualTo("openai:text-embedding-3-large:3072");
	}

	@Test
	void rejectsUnsupportedProvidersAndDistanceMetrics() {
		assertThatThrownBy(() -> new EmbeddingProperties(
				"cohere", null, 1536, 16, null, "COSINE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("provider");

		assertThatThrownBy(() -> new EmbeddingProperties(
				"local", null, 1536, 16, null, "DOT"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("COSINE");
	}

	@Test
	void rejectsInvalidDimensionsBatchesAndCollectionNames() {
		assertThatThrownBy(() -> new EmbeddingProperties(
				"local", null, 0, 16, null, "COSINE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("dimensions");

		assertThatThrownBy(() -> new EmbeddingProperties(
				"local", null, 1536, 0, null, "COSINE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("batch-size");

		assertThatThrownBy(() -> new EmbeddingProperties(
				"openai", null, 1536, 16, "bad collection name", "COSINE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("collection-name");

		assertThatThrownBy(() -> new EmbeddingProperties(
				"openai", null, 3073, 16,
				"documind_chunks_openai_3073_v1", "COSINE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("3072");
	}
}
