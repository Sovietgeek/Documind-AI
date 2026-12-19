package com.documind.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatPropertiesTest {

	@Test
	void acceptsTheDocumentedDefaults() {
		ChatProperties properties = new ChatProperties(6_000, Duration.ofSeconds(30), 800);

		assertThat(properties.maxContextTokens()).isEqualTo(6_000);
		assertThat(properties.requestTimeout()).isEqualTo(Duration.ofSeconds(30));
		assertThat(properties.maxOutputTokens()).isEqualTo(800);
	}

	@Test
	void rejectsInvalidContextBudgets() {
		assertThatThrownBy(() -> new ChatProperties(0, Duration.ofSeconds(30), 800))
				.hasMessageContaining("max-context-tokens");
		assertThatThrownBy(() -> new ChatProperties(100_001, Duration.ofSeconds(30), 800))
				.hasMessageContaining("max-context-tokens");
	}

	@Test
	void rejectsInvalidTimeouts() {
		assertThatThrownBy(() -> new ChatProperties(6_000, null, 800))
				.hasMessageContaining("request-timeout");
		assertThatThrownBy(() -> new ChatProperties(6_000, Duration.ZERO, 800))
				.hasMessageContaining("request-timeout");
		assertThatThrownBy(() -> new ChatProperties(6_000, Duration.ofMinutes(6), 800))
				.hasMessageContaining("request-timeout");
	}

	@Test
	void rejectsInvalidOutputTokenLimits() {
		assertThatThrownBy(() -> new ChatProperties(6_000, Duration.ofSeconds(30), 0))
				.hasMessageContaining("max-output-tokens");
		assertThatThrownBy(() -> new ChatProperties(6_000, Duration.ofSeconds(30), 100_001))
				.hasMessageContaining("max-output-tokens");
	}
}
