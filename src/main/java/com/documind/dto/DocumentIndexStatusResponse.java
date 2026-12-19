package com.documind.dto;

import com.documind.entity.DocumentStatus;

import java.time.Instant;

/**
 * Diagnostic view of MySQL and Qdrant consistency for one document.
 *
 * @param expectedChunkCount chunks stored in MySQL
 * @param pointCount         points currently stored in Qdrant for this document/owner
 * @param consistent         status is INDEXED and both counts match
 */
public record DocumentIndexStatusResponse(
		Long documentId,
		DocumentStatus status,
		int expectedChunkCount,
		long pointCount,
		String collection,
		String embeddingSpace,
		boolean consistent,
		Instant indexedAt
) {
}
