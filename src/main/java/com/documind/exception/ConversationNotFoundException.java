package com.documind.exception;

import org.springframework.http.HttpStatus;

public class ConversationNotFoundException extends ApiException {

	public ConversationNotFoundException(Long id) {
		super(HttpStatus.NOT_FOUND, ApiErrorCode.CONVERSATION_NOT_FOUND,
				"Conversation " + id + " was not found.");
	}
}
