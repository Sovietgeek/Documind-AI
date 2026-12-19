package com.documind.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChunkingPropertiesTest {

	@Test
	void normalizesTheTokenizerEncoding() {
		ChunkingProperties properties = new ChunkingProperties(
				800, 100, 350, 20, 2000, "cl100k_base");

		assertThat(properties.encoding()).isEqualTo("cl100k_base");
	}

	@Test
	void rejectsOverlapThatIsNotSmallerThanTheChunk() {
		assertThatThrownBy(() -> new ChunkingProperties(
				800, 800, 350, 20, 2000, "CL100K_BASE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("overlap-tokens");

		assertThatThrownBy(() -> new ChunkingProperties(
				800, 801, 350, 20, 2000, "CL100K_BASE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("overlap-tokens");
	}

	@Test
	void rejectsUnknownEncodings() {
		assertThatThrownBy(() -> new ChunkingProperties(
				800, 100, 350, 20, 2000, "NOT_A_TOKENIZER"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("Unsupported");
	}

	@Test
	void rejectsNegativeSizesAndZeroChunkLimits() {
		assertThatThrownBy(() -> new ChunkingProperties(
				0, 0, 0, 0, 1, "CL100K_BASE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("chunk-size-tokens");

		assertThatThrownBy(() -> new ChunkingProperties(
				800, 100, 0, 0, 0, "CL100K_BASE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("max-chunks-per-document");

		assertThatThrownBy(() -> new ChunkingProperties(
				800, 100, -1, 0, 2000, "CL100K_BASE"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("min-chunk-size-chars");
	}
}
