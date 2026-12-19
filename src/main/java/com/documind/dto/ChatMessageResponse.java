package com.documind.dto;

import com.documind.entity.MessageCitation;
import com.documind.entity.MessageRole;
import com.documind.entity.MessageStatus;

import java.time.Instant;
import java.util.List;

/**
 * One persisted message in a conversation history response.
 *
 * @param id        message ID
 * @param role      USER or ASSISTANT
 * @param content   message text
 * @param status    COMPLETED, FAILED, or PARTIAL
 * @param model     provider model for an assistant message; {@code null} otherwise
 * @param usage     provider token usage and latency; {@code null} when not applicable
 * @param createdAt UTC creation time
 * @param citations source snapshots attached to the message
 */
public record ChatMessageResponse(
		Long id,
		MessageRole role,
		String content,
		MessageStatus status,
		String model,
		ChatUsageResponse usage,
		Instant createdAt,
		List<ChatCitationResponse> citations
) {

	public static ChatMessageResponse from(com.documind.entity.Message message,
			List<MessageCitation> citations) {
		ChatUsageResponse usage = usage(message);
		return new ChatMessageResponse(
				message.getId(),
				message.getRole(),
				message.getContent(),
				message.getStatus(),
				message.getModel(),
				usage,
				message.getCreatedAt(),
				citations.stream().map(ChatCitationResponse::from).toList());
	}

	private static ChatUsageResponse usage(com.documind.entity.Message message) {
		if (message.getPromptTokens() == null && message.getCompletionTokens() == null
				&& message.getLatencyMs() == null) {
			return null;
		}
		Integer promptTokens = message.getPromptTokens();
		Integer completionTokens = message.getCompletionTokens();
		Integer totalTokens = promptTokens != null && completionTokens != null
				? promptTokens + completionTokens
				: null;
		long latencyMs = message.getLatencyMs() == null ? 0L : message.getLatencyMs();
		return new ChatUsageResponse(promptTokens, completionTokens, totalTokens, latencyMs);
	}
}
