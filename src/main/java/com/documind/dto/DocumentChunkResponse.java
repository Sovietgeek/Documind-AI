package com.documind.dto;

import com.documind.entity.DocumentChunk;

/**
 * Chunk inspection view. Vectors are intentionally not exposed over HTTP.
 */
public record DocumentChunkResponse(
		Long id,
		int chunkIndex,
		int pageNumber,
		String content,
		int tokenCount,
		int characterCount,
		String contentHash,
		String qdrantPointId
) {

	public static DocumentChunkResponse from(DocumentChunk chunk) {
		return new DocumentChunkResponse(
				chunk.getId(),
				chunk.getChunkIndex(),
				chunk.getPageNumber(),
				chunk.getContent(),
				chunk.getTokenCount(),
				chunk.getCharacterCount(),
				chunk.getContentHash(),
				chunk.getQdrantPointId());
	}
}
