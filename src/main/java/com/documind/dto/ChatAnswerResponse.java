package com.documind.dto;

import java.util.List;

/**
 * Grounded answer for one document question.
 *
 * @param documentId        requested document
 * @param conversationId    persisted chat session; created automatically when omitted
 * @param userMessageId     persisted user message ID
 * @param assistantMessageId persisted assistant message ID
 * @param question          normalized question
 * @param answered          false when retrieval was empty or the model reply was not grounded
 * @param answer            validated model answer, or the fixed no-answer message
 * @param citations         authoritative source snapshots offered to the model
 * @param citationValidation deterministic citation checks
 * @param usage             token usage and latency; {@code null} when no model was called
 * @param model             provider-reported model identifier; {@code null} for a no-answer fallback
 * @param retrieval         retrieval settings and counts
 */
public record ChatAnswerResponse(
		Long documentId,
		Long conversationId,
		Long userMessageId,
		Long assistantMessageId,
		String question,
		boolean answered,
		String answer,
		List<ChatCitationResponse> citations,
		ChatCitationValidationResponse citationValidation,
		ChatUsageResponse usage,
		String model,
		ChatRetrievalSummary retrieval
) {

	/**
	 * Returns a copy carrying the IDs assigned when the exchange was persisted.
	 */
	public ChatAnswerResponse withPersistence(Long conversationId, Long userMessageId,
			Long assistantMessageId) {
		return new ChatAnswerResponse(
				documentId,
				conversationId,
				userMessageId,
				assistantMessageId,
				question,
				answered,
				answer,
				citations,
				citationValidation,
				usage,
				model,
				retrieval);
	}
}
