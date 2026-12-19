package com.documind.chat;

import com.documind.chunking.TokenCounter;
import com.documind.config.ChatProperties;
import com.documind.config.RetrievalProperties;
import com.documind.dto.ChatAnswerResponse;
import com.documind.dto.ChatCitationResponse;
import com.documind.dto.ChatRetrievalSummary;
import com.documind.dto.ChatUsageResponse;
import com.documind.dto.RetrievalResponse;
import com.documind.dto.ChatCitationValidationResponse;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.InvalidRequestException;
import com.documind.exception.LlmException;
import com.documind.retrieval.RetrievalService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Grounded question answering over one owned document.
 *
 * <p>The flow is deliberately retrieval-first: the question is embedded and searched
 * with the same tenant and document filters as the Phase 4 API. If no chunk clears the
 * similarity threshold, no language model is called and the response says the document
 * does not contain enough information. Otherwise the ranked chunks are rendered into a
 * bounded prompt, the configured provider is called, and the answer is returned with
 * the sources it cited.</p>
 *
 * <p>Retrieval reduces but does not eliminate hallucinations. The model can still
 * ignore or misread context, and similarity scores are not calibrated confidence
 * values. Callers should treat {@code answered} and citations as evidence aids, not as
 * a guarantee of correctness.</p>
 */
@Service
public class DocumentChatService {

	private static final Logger log = LoggerFactory.getLogger(DocumentChatService.class);

	private final RetrievedSourceResolver resolver;
	private final AnswerCitationValidator validator;

	private final RetrievalService retrievalService;
	private final RagPromptBuilder promptBuilder;
	private final TokenCounter tokenCounter;
	private final ChatProperties chatProperties;
	private final RetrievalProperties retrievalProperties;
	private final ObjectProvider<ChatModel> chatModelProvider;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	public DocumentChatService(RetrievalService retrievalService,
			RagPromptBuilder promptBuilder,
			TokenCounter tokenCounter,
			ChatProperties chatProperties,
			RetrievalProperties retrievalProperties,
			ObjectProvider<ChatModel> chatModelProvider,
			RetrievedSourceResolver resolver, AnswerCitationValidator validator) {
		this.resolver = resolver;
		this.validator = validator;
		this.retrievalService = retrievalService;
		this.promptBuilder = promptBuilder;
		this.tokenCounter = tokenCounter;
		this.chatProperties = chatProperties;
		this.retrievalProperties = retrievalProperties;
		this.chatModelProvider = chatModelProvider;
	}

	public ChatAnswerResponse ask(Long documentId, String question, Integer topK) {
		String normalizedQuestion = normalizeQuestion(question);
		RetrievalResponse retrieval = retrievalService.search(normalizedQuestion, documentId, topK);

		var sources = resolver.resolve(documentId, retrieval.results());
		if (sources.isEmpty()) {
			log.debug("EMPTY_RETRIEVAL for document {}; skipping the model call.",
					documentId);
			return new ChatAnswerResponse(
					documentId, null, null, null,
					normalizedQuestion,
					false,
					RagPromptBuilder.NO_ANSWER_MESSAGE,
					List.of(),
					new ChatCitationValidationResponse(0, 0, false),
					null,
					null,
					new ChatRetrievalSummary(retrieval.topK(), retrieval.similarityThreshold(),
							retrieval.resultCount(), 0));
		}

		ChatModel chatModel = chatModelProvider.getIfAvailable();
		if (chatModel == null) {
			throw LlmException.notConfigured();
		}

		RagPrompt prompt = promptBuilder.build(normalizedQuestion, sources,
				chatProperties.maxContextTokens(), tokenCounter);
		ChatRetrievalSummary summary = new ChatRetrievalSummary(
				retrieval.topK(),
				retrieval.similarityThreshold(),
				retrieval.resultCount(),
				prompt.includedChunks().size());

		EvidenceSelection selection = chatProperties.extractive()
				? EvidenceSelection.from(normalizedQuestion, prompt.includedChunks()) : null;
		RagPrompt modelPrompt = selection == null ? prompt : selection.prompt(prompt);
		long started = System.nanoTime();
		ChatResponse response = callModel(ChatClient.builder(chatModel).build(), modelPrompt);
		long latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);

		String reply = extractAnswer(response);
		String answer = selection == null ? reply : selection.answer(reply);
		var result = validator.validate(answer, prompt.includedChunks().size());
		if (!result.grounded()) {
			log.debug("Answer withheld for document {} ({})", documentId,
					result.insufficient() ? "MODEL_ABSTAIN" : "INVALID_REFERENCE");
		}
		var citations = prompt.includedChunks().stream()
				.map(chunk -> ChatCitationResponse.from(chunk, result.citedRanks().contains(chunk.rank())))
				.toList();
		return new ChatAnswerResponse(documentId, null, null, null, normalizedQuestion,
				result.grounded(), result.answer(), citations,
				new ChatCitationValidationResponse(result.validReferenceCount(),
						result.removedReferenceCount(), result.grounded()),
				usage(response, latencyMs), model(response), summary);
	}

	@PreDestroy
	void shutdown() {
		executor.shutdownNow();
	}

	private String normalizeQuestion(String question) {
		if (question == null || question.isBlank()) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_QUESTION,
					"The question must not be blank.");
		}
		String normalized = question.strip();
		if (normalized.length() > retrievalProperties.maxQueryLength()) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_QUESTION,
					"The question must be at most " + retrievalProperties.maxQueryLength()
							+ " characters.");
		}
		return normalized;
	}

	private ChatResponse callModel(ChatClient chatClient, RagPrompt prompt) {
		CompletableFuture<ChatResponse> future = CompletableFuture.supplyAsync(
				() -> chatClient.prompt()
						.system(prompt.system())
						.user(prompt.user())
						.options(ChatOptions.builder().maxTokens(chatProperties.maxOutputTokens()))
						.call()
						.chatResponse(),
				executor);
		try {
			return future.get(chatProperties.requestTimeout().toMillis(), TimeUnit.MILLISECONDS);
		}
		catch (TimeoutException exception) {
			future.cancel(true);
			throw LlmException.timeout(exception);
		}
		catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw LlmException.unavailable(exception);
		}
		catch (ExecutionException exception) {
			Throwable cause = exception.getCause() == null ? exception : exception.getCause();
			LlmException mapped = LlmFailures.classify(cause);
			if (mapped != null) {
				throw mapped;
			}
			throw new IllegalStateException("Unexpected chat model failure.", cause);
		}
	}

	private String extractAnswer(ChatResponse response) {
		if (response == null || response.getResult() == null
				|| response.getResult().getOutput() == null) {
			throw LlmException.invalidResponse();
		}
		String text = response.getResult().getOutput().getText();
		if (text == null || text.isBlank()) {
			throw LlmException.invalidResponse();
		}
		return text.strip();
	}

	private ChatUsageResponse usage(ChatResponse response, long latencyMs) {
		ChatResponseMetadata metadata = response.getMetadata();
		Usage usage = metadata == null ? null : metadata.getUsage();
		if (usage == null) {
			return new ChatUsageResponse(null, null, null, latencyMs);
		}
		return new ChatUsageResponse(
				usage.getPromptTokens(),
				usage.getCompletionTokens(),
				usage.getTotalTokens(),
				latencyMs);
	}

	private String model(ChatResponse response) {
		ChatResponseMetadata metadata = response.getMetadata();
		return metadata == null ? null : metadata.getModel();
	}
}
