package com.documind.embedding;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic, dependency-free embedding model for offline development and tests.
 *
 * <p>This is feature hashing over words, not a trained semantic model. It is useful
 * for exercising batching, persistence, dimension checks, and the ingestion pipeline
 * without an API key. It must not be used for production retrieval quality.</p>
 */
public class LocalHashEmbeddingModel implements EmbeddingModel {

	private final int dimensions;

	public LocalHashEmbeddingModel(int dimensions) {
		if (dimensions < 1) {
			throw new IllegalArgumentException("Embedding dimensions must be positive.");
		}
		this.dimensions = dimensions;
	}

	@Override
	public EmbeddingResponse call(EmbeddingRequest request) {
		List<Embedding> embeddings = new ArrayList<>(request.getInstructions().size());
		for (int index = 0; index < request.getInstructions().size(); index++) {
			embeddings.add(new Embedding(vectorFor(request.getInstructions().get(index)), index));
		}
		return new EmbeddingResponse(embeddings);
	}

	@Override
	public float[] embed(Document document) {
		return vectorFor(document.getText());
	}

	@Override
	public int dimensions() {
		return dimensions;
	}

	private float[] vectorFor(String text) {
		float[] vector = new float[dimensions];
		String normalized = text == null ? "" : text.toLowerCase(Locale.ROOT);
		String[] tokens = normalized.split("[^\\p{L}\\p{N}]+");

		boolean added = false;
		for (String token : tokens) {
			if (token.isBlank()) {
				continue;
			}
			byte[] hash = sha256(token);
			int bucket = positiveInt(hash, 0) % dimensions;
			float sign = (hash[4] & 1) == 0 ? 1.0f : -1.0f;
			vector[bucket] += sign;
			added = true;
		}

		if (!added) {
			vector[0] = 1.0f;
		}

		normalize(vector);
		return vector;
	}

	private int positiveInt(byte[] hash, int offset) {
		int value = ((hash[offset] & 0xff) << 24)
				| ((hash[offset + 1] & 0xff) << 16)
				| ((hash[offset + 2] & 0xff) << 8)
				| (hash[offset + 3] & 0xff);
		return value & 0x7fffffff;
	}

	private void normalize(float[] vector) {
		double sumSquares = 0.0;
		for (float value : vector) {
			sumSquares += value * value;
		}
		if (sumSquares == 0.0) {
			vector[0] = 1.0f;
			return;
		}
		float norm = (float) Math.sqrt(sumSquares);
		for (int i = 0; i < vector.length; i++) {
			vector[i] /= norm;
		}
	}

	private byte[] sha256(String value) {
		try {
			return MessageDigest.getInstance("SHA-256")
					.digest(value.getBytes(StandardCharsets.UTF_8));
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is not available in this JVM.", exception);
		}
	}
}
