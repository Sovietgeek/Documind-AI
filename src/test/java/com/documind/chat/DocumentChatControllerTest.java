package com.documind.chat;

import com.documind.dto.ChatAnswerResponse;
import com.documind.dto.ChatCitationResponse;
import com.documind.dto.ChatRetrievalSummary;
import com.documind.dto.ChatUsageResponse;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.InvalidRequestException;
import com.documind.exception.LlmException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(DocumentChatController.class)
class DocumentChatControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private DocumentChatService chatService;

	@MockitoBean
	private ConversationService conversations;

	@MockitoBean
	private ChatPersistenceService persistence;

	@Test
	void askReturnsTheGroundedAnswer() throws Exception {
		ChatAnswerResponse response = new ChatAnswerResponse(
				42L, null, null, null,
				"what is the notice period?",
				true,
				"The notice period is 30 days [1].",
				List.of(new ChatCitationResponse(1, 5L, null, 42L, "contract.pdf", 2, 0, 0.87,
						"Either party may terminate with 30 days notice.", true)),
				new com.documind.dto.ChatCitationValidationResponse(1, 0, true),
				new ChatUsageResponse(100, 20, 120, 250),
				"gpt-6-luna",
				new ChatRetrievalSummary(3, 0.30, 1, 1));
		given(persistence.saveExchange(org.mockito.ArgumentMatchers.isNull(),
				org.mockito.ArgumentMatchers.eq(42L), org.mockito.ArgumentMatchers.any()))
				.willReturn(new ChatPersistenceService.SavedExchange(1L, 2L, 3L));
		given(chatService.ask(42L, "what is the notice period?", 3)).willReturn(response);

		mockMvc.perform(post("/api/v1/documents/{id}/ask", 42)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"question":"what is the notice period?","topK":3}
								"""))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.documentId").value(42))
				.andExpect(jsonPath("$.answered").value(true))
				.andExpect(jsonPath("$.answer").value("The notice period is 30 days [1]."))
				.andExpect(jsonPath("$.citations[0].rank").value(1))
				.andExpect(jsonPath("$.citations[0].cited").value(true))
				.andExpect(jsonPath("$.citations[0].pageNumber").value(2))
				.andExpect(jsonPath("$.usage.totalTokens").value(120))
				.andExpect(jsonPath("$.usage.latencyMs").value(250))
				.andExpect(jsonPath("$.model").value("gpt-6-luna"))
				.andExpect(jsonPath("$.retrieval.includedChunkCount").value(1));
	}

	@Test
	void blankQuestionReturnsAProblemDetail() throws Exception {
		given(chatService.ask(42L, "   ", null))
				.willThrow(new InvalidRequestException(ApiErrorCode.INVALID_QUESTION,
						"The question must not be blank."));

		mockMvc.perform(post("/api/v1/documents/{id}/ask", 42)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"question":"   "}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("INVALID_QUESTION"))
				.andExpect(jsonPath("$.detail").value("The question must not be blank."));
	}

	@Test
	void missingChatModelReturnsServiceUnavailable() throws Exception {
		given(chatService.ask(42L, "question", null)).willThrow(LlmException.notConfigured());

		mockMvc.perform(post("/api/v1/documents/{id}/ask", 42)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"question":"question"}
								"""))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("LLM_NOT_CONFIGURED"));
	}

	@Test
	void malformedJsonReturnsBadRequest() throws Exception {
		mockMvc.perform(post("/api/v1/documents/{id}/ask", 42)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}
}
