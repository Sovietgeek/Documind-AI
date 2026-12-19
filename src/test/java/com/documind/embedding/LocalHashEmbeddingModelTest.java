package com.documind.embedding;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class LocalHashEmbeddingModelTest {

	@Test
	void producesDeterministicUnitLengthVectors() {
		LocalHashEmbeddingModel model = new LocalHashEmbeddingModel(32);

		float[] first = model.embed("revenue growth in the fourth quarter");
		float[] second = model.embed("revenue growth in the fourth quarter");

		assertThat(first).hasSize(32).containsExactly(second);
		assertThat(model.dimensions()).isEqualTo(32);
		assertThat(norm(first)).isCloseTo(1.0, within(0.0001));
	}

	@Test
	void differentTextProducesDifferentVectors() {
		LocalHashEmbeddingModel model = new LocalHashEmbeddingModel(64);

		assertThat(Arrays.equals(model.embed("cat"),
				model.embed("quarterly financial report"))).isFalse();
	}

	@Test
	void blankTextProducesAStableFallbackVector() {
		LocalHashEmbeddingModel model = new LocalHashEmbeddingModel(8);

		float[] vector = model.embed("   ");

		assertThat(vector).containsExactly(1.0f, 0, 0, 0, 0, 0, 0, 0);
	}

	@Test
	void rejectsNonPositiveDimensions() {
		assertThatThrownBy(() -> new LocalHashEmbeddingModel(0))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("positive");
	}

	private double norm(float[] vector) {
		double sum = 0.0;
		for (float value : vector) {
			sum += value * value;
		}
		return Math.sqrt(sum);
	}
}
