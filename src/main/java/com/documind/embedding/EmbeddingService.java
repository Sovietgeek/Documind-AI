package com.documind.embedding;

import com.documind.chunking.ChunkDraft;
import com.documind.config.EmbeddingProperties;
import com.documind.exception.ApiException;
import com.documind.exception.EmbeddingDimensionException;
import com.documind.exception.EmbeddingUnavailableException;
import com.documind.exception.InvalidEmbeddingException;
import com.documind.util.Hashing;
import com.documind.util.VectorCodec;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Provider-neutral embedding generation with strict vector validation.
 *
 * <p>The application depends only on Spring AI's {@link EmbeddingModel}. The
 * selected OpenAI or local provider is supplied by configuration, so changing
 * the provider does not change ingestion services.</p>
 */
@Service
public class EmbeddingService {

	private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

	private final EmbeddingModel embeddingModel;
	private final EmbeddingProperties properties;

	public EmbeddingService(EmbeddingModel embeddingModel, EmbeddingProperties properties) {
		this.embeddingModel = embeddingModel;
		this.properties = properties;
	}

	@PostConstruct
	void logConfiguration() {
		log.info("Embedding configuration: provider={}, model={}, dimensions={}, collection={}, distance={}",
				properties.provider(), properties.model(), properties.dimensions(),
				properties.collectionName(), properties.distanceMetric());
	}

	public String provider() {
		return properties.provider();
	}

	public String model() {
		return properties.model();
	}

	public int dimensions() {
		return properties.dimensions();
	}

	public List<EmbeddedChunk> embed(List<ChunkDraft> chunks) {
		var vectors = embedPassages(chunks.stream().map(ChunkDraft::content).toList());
		List<EmbeddedChunk> results = new ArrayList<>(chunks.size());
		for (int i = 0; i < vectors.size(); i++) {
			byte[] encoded = VectorCodec.toBytes(vectors.get(i));
			results.add(new EmbeddedChunk(chunks.get(i), encoded, Hashing.sha256Hex(encoded)));
		}
		return List.copyOf(results);
	}

	public List<float[]> embedPassages(List<String> passages) {
		List<float[]> results = new ArrayList<>(passages.size());
		for (int start = 0; start < passages.size(); start += properties.batchSize()) {
			int end = Math.min(start + properties.batchSize(), passages.size());
			List<String> texts = passages.subList(start, end).stream()
					.map(text -> embeddingInput("search_document", text))
					.toList();

			List<float[]> vectors;
			try {
				vectors = embeddingModel.embed(texts);
			}
			catch (RuntimeException exception) {
				log.error("Embedding provider failed: provider={}, model={}, batchSize={}",
						properties.provider(), properties.model(), texts.size(), exception);
				throw new EmbeddingUnavailableException(exception);
			}

			if (vectors == null || vectors.size() != texts.size()) {
				throw new InvalidEmbeddingException(
						"The embedding provider returned an unexpected number of vectors.");
			}

			for (float[] vector : vectors) {
				results.add(validate(vector));
			}
		}

		return List.copyOf(results);
	}

	/**
	 * Embeds a retrieval query with the same model and applies the same vector checks as
	 * ingestion. A query vector from a different model or dimension must never reach
	 * Qdrant.
	 */
	public float[] embedQuery(String query) {
		if (query == null || query.isBlank()) {
			throw new IllegalArgumentException("The search query must not be blank.");
		}
		try {
			return validate(embeddingModel.embed(embeddingInput("search_query", query)));
		}
		catch (ApiException exception) {
			throw exception;
		}
		catch (RuntimeException exception) {
			log.error("Embedding provider failed while embedding a search query: provider={}, model={}",
					properties.provider(), properties.model(), exception);
			throw new EmbeddingUnavailableException(exception);
		}
	}

	// Nomic distinguishes the retrieval query from the document being indexed.
	private String embeddingInput(String task, String text) {
		return properties.model().startsWith("nomic-embed-text") ? task + ": " + text : text;
	}

	private float[] validate(float[] vector) {
		if (vector == null) {
			throw new InvalidEmbeddingException("The embedding provider returned a null vector.");
		}
		if (vector.length != properties.dimensions()) {
			throw new EmbeddingDimensionException(
					"Embedding dimension mismatch: provider/model returned " + vector.length
							+ " dimensions but the configured Qdrant vector size is "
							+ properties.dimensions() + ".");
		}

		double sumSquares = 0.0;
		for (float value : vector) {
			if (!Float.isFinite(value)) {
				throw new InvalidEmbeddingException(
						"The embedding provider returned a non-finite vector value.");
			}
			sumSquares += value * value;
		}
		if (sumSquares == 0.0) {
			throw new InvalidEmbeddingException(
					"The embedding provider returned an all-zero vector.");
		}
		return vector;
	}

	/**
	 * A chunk and its encoded float32 vector.
	 */
	public record EmbeddedChunk(ChunkDraft chunk, byte[] vector, String vectorHash) {
	}
}
