package com.documind.dto;

import com.documind.entity.Document;
import com.documind.entity.DocumentStatus;

import java.time.Instant;

/**
 * Public document metadata. Storage keys and owner identifiers stay internal.
 */
public record DocumentResponse(
		Long id,
		String originalFilename,
		String mimeType,
		long sizeBytes,
		String sha256,
		int pageCount,
		int chunkCount,
		DocumentStatus status,
		String errorMessage,
		Instant indexedAt,
		Instant createdAt,
		Instant updatedAt
) {

	public static DocumentResponse from(Document document) {
		return new DocumentResponse(
				document.getId(),
				document.getOriginalFilename(),
				document.getMimeType(),
				document.getSizeBytes(),
				document.getSha256(),
				document.getPageCount(),
				document.getChunkCount(),
				document.getStatus(),
				document.getErrorMessage(),
				document.getIndexedAt(),
				document.getCreatedAt(),
				document.getUpdatedAt());
	}
}
