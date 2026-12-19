package com.documind.dto;

/**
 * One retrieval hit with the metadata needed for a grounded citation.
 *
 * @param rank            1-based position in the ranked result list
 * @param pointId         Qdrant point UUID
 * @param documentId      source document
 * @param chunkId         MySQL chunk ID
 * @param chunkIndex      0-based chunk order within the document
 * @param pageNumber      1-based source PDF page
 * @param filename        display filename
 * @param content         chunk text
 * @param score           cosine similarity returned by Qdrant; higher is more similar
 * @param distance        {@code 1 - score}, provided for transparency
 * @param tokenCount      tokens in the chunk
 * @param contentHash     SHA-256 of the chunk text
 * @param embeddingSpace  provider:model:dimensions identity of the vector
 */
public record RetrievedChunkResponse(
		int rank,
		String pointId,
		Long documentId,
		Long chunkId,
		int chunkIndex,
		int pageNumber,
		String filename,
		String content,
		double score,
		double distance,
		int tokenCount,
		String contentHash,
		String embeddingSpace
) {
}
