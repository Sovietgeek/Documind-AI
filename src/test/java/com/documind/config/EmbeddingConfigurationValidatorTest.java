package com.documind.config;

import com.documind.embedding.LocalHashEmbeddingModel;
import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class EmbeddingConfigurationValidatorTest {

	@Test
	void acceptsAConsistentLocalConfiguration() {
		EmbeddingProperties properties = new EmbeddingProperties(
				"local", null, 32, 16, "documind_chunks_local_test_v1", "COSINE");
		MockEnvironment environment = new MockEnvironment()
				.withProperty("spring.ai.model.embedding", "local");

		assertThatCode(() -> new EmbeddingConfigurationValidator(properties,
				new LocalHashEmbeddingModel(32), environment).validate())
				.doesNotThrowAnyException();
	}

	@Test
	void rejectsAProviderSwitchThatDisagreesWithTheModel() {
		EmbeddingProperties properties = new EmbeddingProperties(
				"local", null, 1536, 16, null, "COSINE");
		MockEnvironment environment = new MockEnvironment()
				.withProperty("spring.ai.model.embedding", "openai");

		assertThatThrownBy(() -> new EmbeddingConfigurationValidator(properties,
				new LocalHashEmbeddingModel(1536), environment).validate())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("provider mismatch");
	}

	@Test
	void rejectsALocalModelWithTheWrongDimension() {
		EmbeddingProperties properties = new EmbeddingProperties(
				"local", null, 32, 16, "documind_chunks_local_test_v1", "COSINE");
		MockEnvironment environment = new MockEnvironment()
				.withProperty("spring.ai.model.embedding", "local");

		assertThatThrownBy(() -> new EmbeddingConfigurationValidator(properties,
				new LocalHashEmbeddingModel(16), environment).validate())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("dimension mismatch");
	}

	@Test
	void rejectsALocalModelThatWouldBeMislabeled() {
		EmbeddingProperties properties = new EmbeddingProperties(
				"local", "text-embedding-3-small", 1536, 16,
				"documind_chunks_local_test_v1", "COSINE");
		MockEnvironment environment = new MockEnvironment()
				.withProperty("spring.ai.model.embedding", "local");

		assertThatThrownBy(() -> new EmbeddingConfigurationValidator(properties,
				new LocalHashEmbeddingModel(1536), environment).validate())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("documind-local-hash-v1");
	}

	@Test
	void rejectsOpenAiWithoutAnApiKey() {
		EmbeddingProperties properties = new EmbeddingProperties(
				"openai", null, 1536, 16, null, "COSINE");
		MockEnvironment environment = new MockEnvironment()
				.withProperty("spring.ai.model.embedding", "openai")
				.withProperty("spring.ai.openai.api-key", "")
				.withProperty("spring.ai.openai.embedding.model", "text-embedding-3-small")
				.withProperty("spring.ai.openai.embedding.dimensions", "1536");

		assertThatThrownBy(() -> new EmbeddingConfigurationValidator(properties,
				mock(OpenAiEmbeddingModel.class), environment).validate())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("OPENAI_API_KEY");
	}

	@Test
	void rejectsOpenAiWhenModelOrDimensionDisagrees() {
		EmbeddingProperties properties = new EmbeddingProperties(
				"openai", null, 1536, 16, null, "COSINE");
		MockEnvironment environment = new MockEnvironment()
				.withProperty("spring.ai.model.embedding", "openai")
				.withProperty("spring.ai.openai.api-key", "sk-test")
				.withProperty("spring.ai.openai.embedding.model", "text-embedding-3-large")
				.withProperty("spring.ai.openai.embedding.dimensions", "1024");

		assertThatThrownBy(() -> new EmbeddingConfigurationValidator(properties,
				mock(OpenAiEmbeddingModel.class), environment).validate())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("model mismatch");
	}
}
