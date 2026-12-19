package com.documind.chat;

import com.documind.dto.ChatAnswerResponse;
import com.documind.dto.ChatRequest;
import com.documind.exception.ApiErrorCode;
import com.documind.exception.InvalidRequestException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Grounded document question-answering endpoint.
 *
 * A successful request saves the exchange after provider I/O.
 */
@RestController
@RequestMapping("/api/v1")
public class DocumentChatController {

	private final DocumentChatService chatService;

	private final ConversationService conversations;
	private final ChatPersistenceService persistence;

	public DocumentChatController(DocumentChatService chatService, ConversationService conversations,
			ChatPersistenceService persistence) {
		this.conversations = conversations;
		this.persistence = persistence;
		this.chatService = chatService;
	}

	@PostMapping(
			path = "/documents/{id}/ask",
			consumes = MediaType.APPLICATION_JSON_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public ChatAnswerResponse ask(@PathVariable Long id, @RequestBody ChatRequest request) {
		if (request == null) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_QUESTION,
					"The request body with a question is required.");
		}
		if (request.conversationId() != null
				&& !id.equals(conversations.get(request.conversationId()).documentId())) {
			throw new InvalidRequestException(ApiErrorCode.INVALID_CONVERSATION,
					"Select a conversation for this document.");
		}
		var result = chatService.ask(id, request.question(), request.topK());
		var saved = persistence.saveExchange(request.conversationId(), id,
				new ChatExchangeDraft(result.question(), result.answer(), result.citations(),
						result.usage(), result.model()));
		return result.withPersistence(saved.conversationId(), saved.userMessageId(),
				saved.assistantMessageId());
	}
}
