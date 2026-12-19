package com.documind.chunking;

/**
 * A chunk before it is persisted or embedded.
 */
public record ChunkDraft(
		int chunkIndex,
		int pageNumber,
		String content,
		int tokenCount,
		int characterCount,
		String contentHash,
		String qdrantPointId
) {
}
