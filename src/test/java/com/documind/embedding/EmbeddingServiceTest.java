package com.documind.embedding;

import com.documind.chunking.ChunkDraft;
import com.documind.config.EmbeddingProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.EmbeddingDimensionException;
import com.documind.exception.EmbeddingUnavailableException;
import com.documind.exception.InvalidEmbeddingException;
import com.documind.util.Hashing;
import com.documind.util.VectorCodec;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmbeddingServiceTest {

	private static final EmbeddingProperties PROPERTIES = new EmbeddingProperties(
			"local", "test-model", 4, 2, "test_chunks_v1", "COSINE");

	@Test
	void embedsInConfiguredBatchesAndEncodesEachVector() {
		StubEmbeddingModel model = new StubEmbeddingModel(4,
				text -> new float[] { text.length(), 0.5f, 0.25f, 1.0f });
		EmbeddingService service = new EmbeddingService(model, PROPERTIES);
		List<ChunkDraft> chunks = List.of(chunk(0), chunk(1), chunk(2), chunk(3), chunk(4));

		List<EmbeddingService.EmbeddedChunk> embedded = service.embed(chunks);

		assertThat(model.batchSizes).containsExactly(2, 2, 1);
		assertThat(embedded).hasSize(5);
		for (int i = 0; i < embedded.size(); i++) {
			EmbeddingService.EmbeddedChunk result = embedded.get(i);
			assertThat(result.chunk()).isSameAs(chunks.get(i));
			assertThat(VectorCodec.fromBytes(result.vector())).containsExactly(
					chunks.get(i).content().length(), 0.5f, 0.25f, 1.0f);
			assertThat(result.vectorHash()).isEqualTo(Hashing.sha256Hex(result.vector()));
		}
		assertThat(service.provider()).isEqualTo("local");
		assertThat(service.model()).isEqualTo("test-model");
		assertThat(service.dimensions()).isEqualTo(4);
	}

	@Test
	void emptyInputDoesNotCallTheProvider() {
		StubEmbeddingModel model = new StubEmbeddingModel(4, text -> new float[] { 1, 0, 0, 0 });

		assertThat(new EmbeddingService(model, PROPERTIES).embed(List.of())).isEmpty();
		assertThat(model.batchSizes).isEmpty();
	}

	@Test
	void rejectsVectorsWithTheWrongDimension() {
		EmbeddingService service = new EmbeddingService(
				new StubEmbeddingModel(3, text -> new float[] { 1, 0, 0 }), PROPERTIES);

		assertThatThrownBy(() -> service.embed(List.of(chunk(0))))
				.isInstanceOf(EmbeddingDimensionException.class)
				.hasMessageContaining("3")
				.hasMessageContaining("4")
				.satisfies(exception -> assertThat(((EmbeddingDimensionException) exception).getCode())
						.isEqualTo(ApiErrorCode.EMBEDDING_DIMENSION_MISMATCH));
	}

	@Test
	void rejectsNullNanAndZeroVectors() {
		assertInvalidVector(text -> null, "null");
		assertInvalidVector(text -> new float[] { 1, Float.NaN, 0, 0 }, "non-finite");
		assertInvalidVector(text -> new float[] { 1, Float.POSITIVE_INFINITY, 0, 0 }, "non-finite");
		assertInvalidVector(text -> new float[] { 0, 0, 0, 0 }, "all-zero");
	}

	@Test
	void mapsProviderFailuresToUnavailable() {
		StubEmbeddingModel model = new StubEmbeddingModel(4, text -> new float[] { 1, 0, 0, 0 });
		model.failure = new IllegalStateException("provider down");

		assertThatThrownBy(() -> new EmbeddingService(model, PROPERTIES).embed(List.of(chunk(0))))
				.isInstanceOf(EmbeddingUnavailableException.class)
				.hasCauseInstanceOf(IllegalStateException.class)
				.satisfies(exception -> assertThat(((EmbeddingUnavailableException) exception).getCode())
						.isEqualTo(ApiErrorCode.EMBEDDING_UNAVAILABLE));
	}

	@Test
	void rejectsAnUnexpectedNumberOfVectors() {
		EmbeddingModel model = new StubEmbeddingModel(4, text -> new float[] { 1, 0, 0, 0 }) {
			@Override
			public List<float[]> embed(List<String> texts) {
				return List.of(new float[] { 1, 0, 0, 0 });
			}
		};

		assertThatThrownBy(() -> new EmbeddingService(model, PROPERTIES)
				.embed(List.of(chunk(0), chunk(1))))
				.isInstanceOf(InvalidEmbeddingException.class)
				.hasMessageContaining("unexpected number");
	}

	private void assertInvalidVector(Function<String, float[]> vectorFactory, String messagePart) {
		EmbeddingService service = new EmbeddingService(
				new StubEmbeddingModel(4, vectorFactory), PROPERTIES);

		assertThatThrownBy(() -> service.embed(List.of(chunk(0))))
				.isInstanceOf(InvalidEmbeddingException.class)
				.hasMessageContaining(messagePart);
	}

	private ChunkDraft chunk(int index) {
		String content = "chunk content " + index + " " + UUID.randomUUID();
		return new ChunkDraft(index, 1, content, 5, content.length(),
				Hashing.sha256Hex(content.getBytes(StandardCharsets.UTF_8)),
				UUID.randomUUID().toString());
	}

	private static class StubEmbeddingModel implements EmbeddingModel {

		private final int dimensions;
		private final Function<String, float[]> vectorFactory;
		private final List<Integer> batchSizes = new ArrayList<>();
		private RuntimeException failure;

		StubEmbeddingModel(int dimensions, Function<String, float[]> vectorFactory) {
			this.dimensions = dimensions;
			this.vectorFactory = vectorFactory;
		}

		@Override
		public EmbeddingResponse call(EmbeddingRequest request) {
			List<org.springframework.ai.embedding.Embedding> embeddings = new ArrayList<>();
			for (int i = 0; i < request.getInstructions().size(); i++) {
				embeddings.add(new org.springframework.ai.embedding.Embedding(
						vectorFactory.apply(request.getInstructions().get(i)), i));
			}
			return new EmbeddingResponse(embeddings);
		}

		@Override
		public float[] embed(Document document) {
			return vectorFactory.apply(document.getText());
		}

		@Override
		public List<float[]> embed(List<String> texts) {
			batchSizes.add(texts.size());
			if (failure != null) {
				throw failure;
			}
			return texts.stream().map(vectorFactory).toList();
		}

		@Override
		public int dimensions() {
			return dimensions;
		}
	}
}
