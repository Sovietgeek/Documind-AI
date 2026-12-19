package com.documind.chat;

import com.documind.chunking.TokenCounter;
import com.documind.dto.RetrievedChunkResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.template.TemplateRenderer;
import org.springframework.ai.template.st.StTemplateRenderer;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the grounded RAG prompt from ranked retrieval results.
 *
 * <p>Prompt text lives in classpath resources, not in Java business logic. The templates
 * use angle-bracket placeholders because document text frequently contains JSON-style
 * braces. Source blocks are numbered in rank order so the model can cite them and the
 * API can mark which sources were actually referenced.</p>
 *
 * <p>Sources are added until the token budget would be exceeded. If even the highest
 * ranked source is larger than the budget, it is included anyway so the model always
 * receives the best available evidence; the configured budget is a guardrail, not a
 * hard truncation of a single chunk.</p>
 */
@Component
public class RagPromptBuilder {

	/**
	 * Exact token the model must return when the sources are insufficient. Keeping this
	 * separate from the user-facing sentence makes no-answer detection deterministic.
	 */
	public static final String NO_ANSWER_SENTINEL = "INSUFFICIENT_CONTEXT";

	public static final String NO_ANSWER_MESSAGE =
			"I don't have enough information in the provided document to answer that question.";

	private static final TemplateRenderer RENDERER = StTemplateRenderer.builder()
			.startDelimiterToken('<')
			.endDelimiterToken('>')
			.build();

	private final PromptTemplate systemTemplate;
	private final PromptTemplate userTemplate;

	public RagPromptBuilder() {
		this.systemTemplate = PromptTemplate.builder()
				.resource(new ClassPathResource("prompts/rag-system.st"))
				.renderer(RENDERER)
				.build();
		this.userTemplate = PromptTemplate.builder()
				.resource(new ClassPathResource("prompts/rag-user.st"))
				.renderer(RENDERER)
				.build();
	}

	public RagPrompt build(String question, List<RetrievedChunkResponse> chunks,
			int maxContextTokens, TokenCounter tokenCounter) {
		StringBuilder context = new StringBuilder();
		List<RetrievedChunkResponse> included = new ArrayList<>();
		int contextTokens = 0;

		for (RetrievedChunkResponse chunk : chunks) {
			String block = formatChunk(chunk);
			int blockTokens = tokenCounter.count(block);
			if (!included.isEmpty() && contextTokens + blockTokens > maxContextTokens) {
				break;
			}
			if (!context.isEmpty()) {
				context.append("\n\n");
			}
			context.append(block);
			included.add(chunk);
			contextTokens += blockTokens;
		}

		String system = systemTemplate.render(Map.of("noAnswerSentinel", NO_ANSWER_SENTINEL));
		String user = userTemplate.render(Map.of(
				"question", question,
				"context", context.toString(),
				"noAnswerSentinel", NO_ANSWER_SENTINEL));

		return new RagPrompt(system, user, List.copyOf(included), contextTokens);
	}

	private String formatChunk(RetrievedChunkResponse chunk) {
		String filename = chunk.filename() == null ? "unknown" : chunk.filename();
		return "[SOURCE " + chunk.rank() + "]\n"
				+ "filename: " + filename + "\n"
				+ "page: " + chunk.pageNumber() + "\n"
				+ "chunk-index: " + chunk.chunkIndex() + "\n"
				+ "similarity: " + String.format(Locale.ROOT, "%.3f", chunk.score()) + "\n"
				+ "content:\n"
				+ chunk.content() + "\n"
				+ "[/SOURCE " + chunk.rank() + "]";
	}
}
