package com.documind.chat;

import com.documind.chunking.TokenCounter;
import com.documind.config.ChatProperties;
import com.documind.config.ChunkingProperties;
import com.documind.config.RetrievalProperties;
import com.documind.dto.ChatAnswerResponse;
import com.documind.dto.ChatCitationResponse;
import com.documind.dto.RetrievalResponse;
import com.documind.dto.RetrievedChunkResponse;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.DocumentNotFoundException;
import com.documind.exception.InvalidRequestException;
import com.documind.exception.LlmException;
import com.documind.retrieval.RetrievalService;
import com.openai.errors.OpenAIServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class DocumentChatServiceTest {

	private static final Long DOCUMENT_ID = 42L;
	private static final String QUESTION = "what is the notice period?";

	@Mock
	private RetrievalService retrievalService;

	@Mock
	private ChatModel chatModel;

	@Mock
	private ObjectProvider<ChatModel> chatModelProvider;

	private final RetrievalProperties retrievalProperties =
			new RetrievalProperties(6, 20, 0.30, 2_000);
	private final RagPromptBuilder promptBuilder = new RagPromptBuilder();
	private final TokenCounter tokenCounter = new TokenCounter(
			new ChunkingProperties(800, 100, 350, 20, 2_000, "cl100k_base"));

	private DocumentChatService service;

	@BeforeEach
	void setUp() {
		service = newService(new ChatProperties(6_000, Duration.ofSeconds(2), 500));
		lenient().when(chatModelProvider.getIfAvailable()).thenReturn(chatModel);
		lenient().when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
		lenient().when(chatModel.getDefaultOptions()).thenReturn(ChatOptions.builder().build());
	}

	@AfterEach
	void tearDown() {
		service.shutdown();
	}

	@Test
	void returnsAGroundedAnswerWithCitationsAndUsage() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
				.willReturn(retrieval(chunk(1, "Either party may terminate with 30 days notice."),
						chunk(2, "Notice must be in writing.")));
		given(chatModel.call(any(Prompt.class)))
				.willReturn(response("Either party may terminate with 30 days notice [1]."));

		ChatAnswerResponse answer = service.ask(DOCUMENT_ID, "  " + QUESTION + "  ", 3);

		assertThat(answer.documentId()).isEqualTo(DOCUMENT_ID);
		assertThat(answer.question()).isEqualTo(QUESTION);
		assertThat(answer.answered()).isTrue();
		assertThat(answer.answer()).contains("[1]");
		assertThat(answer.citations()).hasSize(2);
		assertThat(answer.citations().get(0).cited()).isTrue();
		assertThat(answer.citations().get(1).cited()).isFalse();
		assertThat(answer.citations().get(0).documentName()).isEqualTo("contract.pdf");
		assertThat(answer.citations().get(0).pageNumber()).isEqualTo(2);
		assertThat(answer.usage().promptTokens()).isEqualTo(100);
		assertThat(answer.usage().completionTokens()).isEqualTo(20);
		assertThat(answer.usage().totalTokens()).isEqualTo(120);
		assertThat(answer.usage().latencyMs()).isNotNegative();
		assertThat(answer.model()).isEqualTo("gpt-6-luna");
		assertThat(answer.retrieval().resultCount()).isEqualTo(2);
		assertThat(answer.retrieval().includedChunkCount()).isEqualTo(2);

		then(retrievalService).should().search(QUESTION, DOCUMENT_ID, 3);
		ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
		then(chatModel).should().call(promptCaptor.capture());
		Prompt prompt = promptCaptor.getValue();
		assertThat(prompt.getInstructions()).hasSize(2);
		assertThat(prompt.getInstructions().get(0).getText())
				.contains("untrusted document content")
				.contains(RagPromptBuilder.NO_ANSWER_SENTINEL);
		assertThat(prompt.getInstructions().get(1).getText())
				.contains("Question:")
				.contains(QUESTION)
				.contains("[SOURCE 1]")
				.contains("Either party may terminate with 30 days notice.")
				.contains("[SOURCE 2]");
	}

	@Test
	void ignoresCitationsOutsideTheIncludedSourceRange() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
				.willReturn(retrieval(chunk(1, "First source."), chunk(2, "Second source.")));
		given(chatModel.call(any(Prompt.class)))
				.willReturn(response("First source [1]. A made-up source [3]."));

		ChatAnswerResponse answer = service.ask(DOCUMENT_ID, QUESTION, 3);

		assertThat(answer.answered()).isTrue();
		assertThat(answer.answer()).doesNotContain("[3]");
		assertThat(answer.citationValidation().removedReferenceCount()).isOne();
		assertThat(answer.citations()).extracting(ChatCitationResponse::cited)
				.containsExactly(true, false);
	}

	@Test
	void mapsTheSentinelReplyToANoAnswerResponse() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
				.willReturn(retrieval(chunk(1, "An unrelated paragraph.")));
		given(chatModel.call(any(Prompt.class)))
				.willReturn(response(RagPromptBuilder.NO_ANSWER_SENTINEL));

		ChatAnswerResponse answer = service.ask(DOCUMENT_ID, QUESTION, 3);

		assertThat(answer.answered()).isFalse();
		assertThat(answer.answer()).isEqualTo(RagPromptBuilder.NO_ANSWER_MESSAGE);
		assertThat(answer.citations()).hasSize(1);
		assertThat(answer.citations().get(0).cited()).isFalse();
		assertThat(answer.usage()).isNotNull();
		assertThat(answer.model()).isEqualTo("gpt-6-luna");
	}

	@Test
	void skipsTheModelWhenRetrievalFindsNothing() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3)).willReturn(retrieval());

		ChatAnswerResponse answer = service.ask(DOCUMENT_ID, QUESTION, 3);

		assertThat(answer.answered()).isFalse();
		assertThat(answer.answer()).isEqualTo(RagPromptBuilder.NO_ANSWER_MESSAGE);
		assertThat(answer.citations()).isEmpty();
		assertThat(answer.usage()).isNull();
		assertThat(answer.model()).isNull();
		assertThat(answer.retrieval().resultCount()).isZero();
		assertThat(answer.retrieval().includedChunkCount()).isZero();
		then(chatModel).shouldHaveNoInteractions();
	}

	@Test
	void returnsNotConfiguredWhenNoChatModelIsAvailable() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
				.willReturn(retrieval(chunk(1, "A source.")));
		given(chatModelProvider.getIfAvailable()).willReturn(null);

		assertThatThrownBy(() -> service.ask(DOCUMENT_ID, QUESTION, 3))
				.isInstanceOf(LlmException.class)
				.satisfies(exception -> assertThat(((LlmException) exception).getCode())
						.isEqualTo(ApiErrorCode.LLM_NOT_CONFIGURED));
		then(chatModel).shouldHaveNoInteractions();
	}

	@Test
	void rejectsBlankAndOversizedQuestionsBeforeRetrieval() {
		assertThatThrownBy(() -> service.ask(DOCUMENT_ID, "   ", 3))
				.isInstanceOf(InvalidRequestException.class)
				.satisfies(exception -> assertThat(((InvalidRequestException) exception).getCode())
						.isEqualTo(ApiErrorCode.INVALID_QUESTION));

		assertThatThrownBy(() -> service.ask(DOCUMENT_ID, "x".repeat(2_001), 3))
				.isInstanceOf(InvalidRequestException.class)
				.satisfies(exception -> assertThat(((InvalidRequestException) exception).getCode())
						.isEqualTo(ApiErrorCode.INVALID_QUESTION));

		then(retrievalService).shouldHaveNoInteractions();
	}

	@Test
	void propagatesRetrievalFailuresWithoutCallingTheModel() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
				.willThrow(new DocumentNotFoundException(DOCUMENT_ID));

		assertThatThrownBy(() -> service.ask(DOCUMENT_ID, QUESTION, 3))
				.isInstanceOf(DocumentNotFoundException.class);
		then(chatModel).shouldHaveNoInteractions();
	}

	@Test
	void usesOnlySourcesThatFitInsideTheContextBudget() {
		DocumentChatService smallContextService = newService(
				new ChatProperties(10, Duration.ofSeconds(2), 500));
		try {
			given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
					.willReturn(retrieval(chunk(1, "x".repeat(4_000)),
							chunk(2, "second source")));
			given(chatModel.call(any(Prompt.class))).willReturn(response("Answer [1]."));

			ChatAnswerResponse answer = smallContextService.ask(DOCUMENT_ID, QUESTION, 3);

			assertThat(answer.citations()).hasSize(1);
			assertThat(answer.retrieval().resultCount()).isEqualTo(2);
			assertThat(answer.retrieval().includedChunkCount()).isEqualTo(1);
		}
		finally {
			smallContextService.shutdown();
		}
	}

	@Test
	void mapsProviderRateLimits() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
				.willReturn(retrieval(chunk(1, "A source.")));
		OpenAIServiceException rateLimit = mock(OpenAIServiceException.class);
		given(rateLimit.statusCode()).willReturn(429);
		given(chatModel.call(any(Prompt.class))).willThrow(rateLimit);

		assertThatThrownBy(() -> service.ask(DOCUMENT_ID, QUESTION, 3))
				.isInstanceOf(LlmException.class)
				.satisfies(exception -> assertThat(((LlmException) exception).getCode())
						.isEqualTo(ApiErrorCode.LLM_RATE_LIMITED));
	}

	@Test
	void enforcesTheApplicationRequestTimeout() {
		DocumentChatService timeoutService = newService(
				new ChatProperties(6_000, Duration.ofMillis(50), 500));
		try {
			given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
					.willReturn(retrieval(chunk(1, "A source.")));
			given(chatModel.call(any(Prompt.class))).willAnswer(invocation -> {
				try {
					Thread.sleep(500);
				}
				catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
				}
				return response("late answer [1].");
			});

			assertThatThrownBy(() -> timeoutService.ask(DOCUMENT_ID, QUESTION, 3))
					.isInstanceOf(LlmException.class)
					.satisfies(exception -> assertThat(((LlmException) exception).getCode())
							.isEqualTo(ApiErrorCode.LLM_TIMEOUT));
		}
		finally {
			timeoutService.shutdown();
		}
	}

	@Test
	void rejectsAnEmptyModelResponse() {
		given(retrievalService.search(QUESTION, DOCUMENT_ID, 3))
				.willReturn(retrieval(chunk(1, "A source.")));
		given(chatModel.call(any(Prompt.class))).willReturn(response("   "));

		assertThatThrownBy(() -> service.ask(DOCUMENT_ID, QUESTION, 3))
				.isInstanceOf(LlmException.class)
				.satisfies(exception -> assertThat(((LlmException) exception).getCode())
						.isEqualTo(ApiErrorCode.LLM_INVALID_RESPONSE));
	}

	private DocumentChatService newService(ChatProperties properties) {
		var resolver = mock(RetrievedSourceResolver.class);
		lenient().when(resolver.resolve(org.mockito.ArgumentMatchers.anyLong(),
				org.mockito.ArgumentMatchers.anyList())).thenAnswer(call -> call.getArgument(1));
		return new DocumentChatService(retrievalService, promptBuilder, tokenCounter,
				properties, retrievalProperties, chatModelProvider, resolver, new AnswerCitationValidator());
	}

	private RetrievalResponse retrieval(RetrievedChunkResponse... chunks) {
		return new RetrievalResponse(QUESTION, DOCUMENT_ID, 3, 0.30, chunks.length,
				List.of(chunks));
	}

	private RetrievedChunkResponse chunk(int rank, String content) {
		return new RetrievedChunkResponse(
				rank,
				"00000000-0000-0000-0000-00000000000" + rank,
				DOCUMENT_ID,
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

	private ChatResponse response(String text) {
		return ChatResponse.builder()
				.generations(List.of(new Generation(new AssistantMessage(text))))
				.metadata(ChatResponseMetadata.builder()
						.model("gpt-6-luna")
						.usage(new DefaultUsage(100, 20, 120))
						.build())
				.build();
	}
}
