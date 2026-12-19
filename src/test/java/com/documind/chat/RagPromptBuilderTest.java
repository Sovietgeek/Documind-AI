package com.documind.chat;

import com.documind.chunking.TokenCounter;
import com.documind.config.ChunkingProperties;
import com.documind.dto.RetrievedChunkResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RagPromptBuilderTest {

	private final RagPromptBuilder builder = new RagPromptBuilder();
	private final TokenCounter tokenCounter = new TokenCounter(
			new ChunkingProperties(800, 100, 350, 20, 2_000, "cl100k_base"));

	@Test
	void rendersNumberedSourcesAndTheQuestion() {
		RagPrompt prompt = builder.build("What is the notice period?",
				List.of(chunk(1, "Either party may terminate with 30 days notice."),
						chunk(2, "Notice must be in writing.")),
				6_000, tokenCounter);

		assertThat(prompt.system())
				.contains(RagPromptBuilder.NO_ANSWER_SENTINEL)
				.contains("untrusted document content")
				.contains("Cite every factual sentence");
		assertThat(prompt.user())
				.contains("Question:")
				.contains("What is the notice period?")
				.contains("[SOURCE 1]")
				.contains("filename: contract.pdf")
				.contains("page: 2")
				.contains("Either party may terminate with 30 days notice.")
				.contains("[SOURCE 2]")
				.contains("Notice must be in writing.");
		assertThat(prompt.includedChunks()).hasSize(2);
		assertThat(prompt.contextTokens()).isPositive();
	}

	@Test
	void stopsAtTheContextBudgetAndKeepsTheHighestRankedSource() {
		RagPrompt prompt = builder.build("question",
				List.of(chunk(1, "x".repeat(4_000)), chunk(2, "second source")),
				10, tokenCounter);

		assertThat(prompt.includedChunks()).hasSize(1);
		assertThat(prompt.includedChunks().get(0).rank()).isEqualTo(1);
		assertThat(prompt.user()).contains("[SOURCE 1]").doesNotContain("[SOURCE 2]");
	}

	@Test
	void keepsBracesAndAngleBracketsInQuestionsAndSourceTextLiteral() {
		RagPrompt prompt = builder.build("What does {\"status\": \"ok\"} and <b> mean?",
				List.of(chunk(1, "The payload {\"status\": \"ok\"} uses <b> for bold.")),
				6_000, tokenCounter);

		assertThat(prompt.user())
				.contains("What does {\"status\": \"ok\"} and <b> mean?")
				.contains("The payload {\"status\": \"ok\"} uses <b> for bold.");
	}

	private RetrievedChunkResponse chunk(int rank, String content) {
		return new RetrievedChunkResponse(
				rank,
				"00000000-0000-0000-0000-00000000000" + rank,
				42L,
				100L + rank,
				rank - 1,
				2,
				"contract.pdf",
				content,
				0.87,
				0.13,
				9,
				"a".repeat(64),
				"local:documind-local-hash-v1:1536");
	}
}
