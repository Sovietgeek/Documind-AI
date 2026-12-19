package com.documind.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QdrantPropertiesTest {

	@Test
	void normalizesBlankConnectionValues() {
		QdrantProperties properties = new QdrantProperties(
				"  ", 6334, false, "  ", 10, 64, true, true);

		assertThat(properties.host()).isEqualTo("localhost");
		assertThat(properties.normalizedApiKey()).isNull();
		assertThat(properties.endpoint()).isEqualTo("http://localhost:6334");
		assertThat(properties.timeout().toSeconds()).isEqualTo(10);
	}

	@Test
	void usesHttpsInTheEndpointWhenTlsIsEnabled() {
		QdrantProperties properties = new QdrantProperties(
				"qdrant.example.com", 443, true, "secret", 5, 32, true, true);

		assertThat(properties.endpoint()).isEqualTo("https://qdrant.example.com:443");
		assertThat(properties.normalizedApiKey()).isEqualTo("secret");
	}

	@Test
	void rejectsInvalidPortTimeoutAndBatchSize() {
		assertThatThrownBy(() -> new QdrantProperties(
				"localhost", 0, false, null, 10, 64, true, true))
				.hasMessageContaining("port");

		assertThatThrownBy(() -> new QdrantProperties(
				"localhost", 6334, false, null, 0, 64, true, true))
				.hasMessageContaining("timeout-seconds");

		assertThatThrownBy(() -> new QdrantProperties(
				"localhost", 6334, false, null, 10, 0, true, true))
				.hasMessageContaining("upsert-batch-size");

		assertThatThrownBy(() -> new QdrantProperties(
				"localhost", 6334, false, null, 10, 513, true, true))
				.hasMessageContaining("upsert-batch-size");
	}
}
