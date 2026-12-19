package com.documind.dto;

import java.util.List;

/**
 * Ranked retrieval response.
 *
 * @param query               normalized question text
 * @param documentId          requested document filter, or {@code null} for all owned documents
 * @param topK                requested result limit
 * @param similarityThreshold cosine-similarity floor applied by Qdrant
 * @param resultCount         number of results returned
 * @param results             ranked chunks
 */
public record RetrievalResponse(
		String query,
		Long documentId,
		int topK,
		double similarityThreshold,
		int resultCount,
		List<RetrievedChunkResponse> results
) {
}
