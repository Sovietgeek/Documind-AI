package com.documind.chat;

import com.documind.dto.RetrievedChunkResponse;

import java.util.List;

/**
 * Rendered system and user messages for one grounded answer request.
 *
 * @param system          provider-neutral system instructions
 * @param user            question and numbered source context
 * @param includedChunks  sources that fit inside the context budget, in rank order
 * @param contextTokens   token count of the rendered source block
 */
public record RagPrompt(
		String system,
		String user,
		List<RetrievedChunkResponse> includedChunks,
		int contextTokens
) {
}
