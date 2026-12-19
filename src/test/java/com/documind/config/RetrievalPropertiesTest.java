package com.documind.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RetrievalPropertiesTest {

	@Test
	void acceptsTheDocumentedDefaults() {
		RetrievalProperties properties = new RetrievalProperties(6, 20, 0.30, 2_000);

		assertThat(properties.topK()).isEqualTo(6);
		assertThat(properties.maxTopK()).isEqualTo(20);
		assertThat(properties.similarityThreshold()).isEqualTo(0.30);
		assertThat(properties.maxQueryLength()).isEqualTo(2_000);
	}

	@Test
	void rejectsAnInvalidTopKRange() {
		assertThatThrownBy(() -> new RetrievalProperties(0, 20, 0.30, 2_000))
				.hasMessageContaining("top-k");

		assertThatThrownBy(() -> new RetrievalProperties(10, 5, 0.30, 2_000))
				.hasMessageContaining("max-top-k");

		assertThatThrownBy(() -> new RetrievalProperties(6, 101, 0.30, 2_000))
				.hasMessageContaining("max-top-k");
	}

	@Test
	void rejectsAThresholdOutsideTheCosineRange() {
		assertThatThrownBy(() -> new RetrievalProperties(6, 20, -0.01, 2_000))
				.hasMessageContaining("similarity-threshold");

		assertThatThrownBy(() -> new RetrievalProperties(6, 20, 1.01, 2_000))
				.hasMessageContaining("similarity-threshold");
	}

	@Test
	void rejectsAnInvalidQueryLengthLimit() {
		assertThatThrownBy(() -> new RetrievalProperties(6, 20, 0.30, 0))
				.hasMessageContaining("max-query-length");

		assertThatThrownBy(() -> new RetrievalProperties(6, 20, 0.30, 10_001))
				.hasMessageContaining("max-query-length");
	}
}
