package com.documind.dto;

/**
 * Retrieval settings and counts used to answer one question.
 *
 * @param topK                 requested retrieval limit
 * @param similarityThreshold  cosine-similarity floor
 * @param resultCount          chunks returned by Qdrant
 * @param includedChunkCount   chunks that fit inside the prompt context budget
 */
public record ChatRetrievalSummary(
		int topK,
		double similarityThreshold,
		int resultCount,
		int includedChunkCount
) {
}
