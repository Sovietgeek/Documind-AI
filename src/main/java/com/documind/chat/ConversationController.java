package com.documind.chat;

import com.documind.dto.ChatMessageResponse;
import com.documind.dto.ConversationResponse;
import com.documind.dto.PageResponse;
import com.documind.exception.InvalidRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ConversationController {
	private final ConversationService conversations;

	public ConversationController(ConversationService conversations) {
		this.conversations = conversations;
	}

	@GetMapping("/documents/{id}/conversations")
	public PageResponse<ConversationResponse> list(@PathVariable Long id,
			@RequestParam(defaultValue = "0") int page) {
		return conversations.listByDocument(id, page(page, Sort.by("updatedAt", "id").descending()));
	}

	@GetMapping("/conversations/{id}/messages")
	public PageResponse<ChatMessageResponse> messages(@PathVariable Long id,
			@RequestParam(defaultValue = "0") int page) {
		return conversations.messages(id, page(page, Sort.by("id")));
	}

	private PageRequest page(int page, Sort sort) {
		if (page < 0) {
			throw new InvalidRequestException("Page must be zero or greater.");
		}
		return PageRequest.of(page, 50, sort);
	}
}
