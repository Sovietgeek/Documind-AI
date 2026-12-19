package com.documind.util;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Compact, lossless float32 vector encoding for MySQL storage.
 */
public final class VectorCodec {

	private VectorCodec() {
	}

	public static byte[] toBytes(float[] vector) {
		if (vector == null) {
			throw new IllegalArgumentException("Vector cannot be null.");
		}
		ByteBuffer buffer = ByteBuffer.allocate(vector.length * Float.BYTES)
				.order(ByteOrder.BIG_ENDIAN);
		for (float value : vector) {
			buffer.putFloat(value);
		}
		return buffer.array();
	}

	public static float[] fromBytes(byte[] bytes) {
		if (bytes == null || bytes.length == 0 || bytes.length % Float.BYTES != 0) {
			throw new IllegalArgumentException("Invalid encoded vector length.");
		}
		ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
		float[] vector = new float[bytes.length / Float.BYTES];
		for (int i = 0; i < vector.length; i++) {
			vector[i] = buffer.getFloat();
		}
		return vector;
	}
}
