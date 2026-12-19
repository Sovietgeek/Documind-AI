package com.documind.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VectorCodecTest {

	@Test
	void roundTripsFloat32VectorsInBigEndianOrder() {
		float[] vector = { 1.5f, -2.25f, 0.0f, Float.MAX_VALUE };

		byte[] encoded = VectorCodec.toBytes(vector);

		assertThat(encoded).hasSize(vector.length * Float.BYTES);
		assertThat(encoded[0]).isEqualTo((byte) 0x3F);
		assertThat(encoded[1]).isEqualTo((byte) 0xC0);
		assertThat(VectorCodec.fromBytes(encoded)).containsExactly(vector);
	}

	@Test
	void rejectsNullAndMalformedEncodings() {
		assertThatThrownBy(() -> VectorCodec.toBytes(null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("null");

		assertThatThrownBy(() -> VectorCodec.fromBytes(null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("length");

		assertThatThrownBy(() -> VectorCodec.fromBytes(new byte[] { 1, 2, 3 }))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("length");
	}
}
