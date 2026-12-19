package com.documind.chat;

import com.documind.dto.ChatCitationResponse;
import com.documind.dto.ChatUsageResponse;

import java.util.List;

/**
 * The parts of a completed exchange that are written to chat history.
 */
record ChatExchangeDraft(
		String question,
		String answer,
		List<ChatCitationResponse> citations,
		ChatUsageResponse usage,
		String model
) {
}
