package com.documind.chunking;

import com.documind.config.ChunkingProperties;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.ChunkingException;
import com.documind.util.Hashing;
import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChunkingServiceTest {

	private static final Encoding ENCODING = Encodings.newLazyEncodingRegistry()
			.getEncoding(EncodingType.CL100K_BASE);

	@Test
	void keepsShortStatementsAndValuesWithTheirOriginalPages() {
		var settings = new ChunkingProperties(80, 5, 10, 20, 8, "CL100K_BASE");
		var service = new ChunkingService(settings, new TokenCounter(settings));
		var chunks = service.chunk(List.of(new ChunkingService.PageText(1, "Page 1"),
				new ChunkingService.PageText(2, "Dogs are welcome."),
				new ChunkingService.PageText(3, "Fee: $6"),
				new ChunkingService.PageText(4, "123")));
		assertThat(chunks).extracting(ChunkDraft::pageNumber).containsExactly(2, 3);
	}

	@Test
	void splitsEachPageAndPreservesOneBasedPageNumbers() {
		ChunkingService service = service(100, 10, 0, 100);
		String pageOne = "Page one " + UUID.randomUUID();
		String pageThree = "Page three " + UUID.randomUUID();

		List<ChunkDraft> chunks = service.chunk(List.of(
				new ChunkingService.PageText(1, pageOne),
				new ChunkingService.PageText(2, "   "),
				new ChunkingService.PageText(3, pageThree)));

		assertThat(chunks).hasSize(2);
		assertThat(chunks).extracting(ChunkDraft::chunkIndex).containsExactly(0, 1);
		assertThat(chunks).extracting(ChunkDraft::pageNumber).containsExactly(1, 3);
		assertThat(chunks.get(0).content()).isEqualTo(pageOne);
		assertThat(chunks.get(1).content()).isEqualTo(pageThree);
		assertThat(chunks).allSatisfy(chunk -> {
			assertThat(chunk.tokenCount()).isPositive();
			assertThat(chunk.characterCount()).isEqualTo(chunk.content().length());
			assertThat(chunk.contentHash()).isEqualTo(Hashing.sha256Hex(
					chunk.content().getBytes(StandardCharsets.UTF_8)));
			assertThat(UUID.fromString(chunk.qdrantPointId())).isNotNull();
		});
		assertThat(chunks).extracting(ChunkDraft::qdrantPointId).doesNotHaveDuplicates();
	}

	@Test
	void producesTokenBoundedChunksWithExactOverlap() {
		ChunkingService service = service(30, 8, 0, 100);
		List<ChunkDraft> chunks = service.chunk(List.of(
				new ChunkingService.PageText(1, words(300))));

		assertThat(chunks.size()).isGreaterThan(2);
		List<List<Integer>> tokens = new java.util.ArrayList<>();
		for (int i = 0; i < chunks.size(); i++) {
			// Chunk content is trimmed. Re-add the boundary space so the tokenizer
			// sees the same leading-space token that the splitter used.
			String text = i == 0 ? chunks.get(i).content() : " " + chunks.get(i).content();
			tokens.add(ENCODING.encode(text).boxed());
		}

		for (List<Integer> chunkTokens : tokens) {
			assertThat(chunkTokens.size()).isLessThanOrEqualTo(30);
		}
		for (int i = 1; i < tokens.size(); i++) {
			List<Integer> previous = tokens.get(i - 1);
			List<Integer> current = tokens.get(i);
			int shared = Math.min(8, Math.min(previous.size(), current.size()));
			assertThat(current.subList(0, shared)).isEqualTo(
					previous.subList(previous.size() - shared, previous.size()));
		}
	}

	@Test
	void rejectsDocumentWithNoUsableChunks() {
		ChunkingService service = service(100, 10, 0, 100);

		assertThatThrownBy(() -> service.chunk(List.of(
				new ChunkingService.PageText(1, " "),
				new ChunkingService.PageText(2, "\n\t"))))
				.isInstanceOf(ChunkingException.class)
				.satisfies(exception -> assertThat(((ChunkingException) exception).getCode())
						.isEqualTo(ApiErrorCode.DOCUMENT_NO_CHUNKS));
	}

	@Test
	void rejectsDocumentsAboveTheChunkLimit() {
		ChunkingService service = service(20, 5, 0, 2);

		assertThatThrownBy(() -> service.chunk(List.of(
				new ChunkingService.PageText(1, words(200)))))
				.isInstanceOf(ChunkingException.class)
				.satisfies(exception -> assertThat(((ChunkingException) exception).getCode())
						.isEqualTo(ApiErrorCode.DOCUMENT_TOO_MANY_CHUNKS));
	}

	private ChunkingService service(int chunkSize, int overlap, int minChars, int maxChunks) {
		ChunkingProperties properties = new ChunkingProperties(
				chunkSize, overlap, minChars, 1, maxChunks, "CL100K_BASE");
		return new ChunkingService(properties, new TokenCounter(properties));
	}

	private String words(int count) {
		List<String> words = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			words.add("token" + i);
		}
		return String.join(" ", words);
	}
}
