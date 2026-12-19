package com.documind.dto;

/**
 * A question scoped to one indexed document.
 *
 * @param question       natural-language question
 * @param topK           optional retrieval limit; defaults to {@code documind.retrieval.top-k}
 * @param conversationId optional existing session for this document; when omitted a new
 *                       session is created and returned
 */
public record ChatRequest(String question, Integer topK, Long conversationId) {
}
