package com.documind.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CloudConfigurationTest {
	private final MockEnvironment env = new MockEnvironment()
			.withProperty("DB_URL", "jdbc:mysql://mysql:3306/documind")
			.withProperty("DB_USERNAME", "test")
			.withProperty("DB_PASSWORD", "test")
			.withProperty("QDRANT_HOST", "qdrant");

	@Test
	void rejectsSharedWorkspace() {
		env.setActiveProfiles("cloud", "ollama", "demo");
		assertThatThrownBy(() -> new CloudConfiguration(env)).hasMessageContaining("shared demo");
	}

	@Test
	void requiresAnExplicitOllamaEndpoint() {
		env.setActiveProfiles("cloud", "ollama");
		assertThatThrownBy(() -> new CloudConfiguration(env)).hasMessageContaining("OLLAMA_BASE_URL");
		env.setProperty("OLLAMA_BASE_URL", "http://ollama:11434");
		assertThatCode(() -> new CloudConfiguration(env)).doesNotThrowAnyException();
	}

	@Test
	void rejectsConflictingProviders() {
		env.setActiveProfiles("cloud", "ollama", "openai");
		assertThatThrownBy(() -> new CloudConfiguration(env)).hasMessageContaining("exactly one");
	}
}
