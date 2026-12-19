package com.documind.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Stored vectors do not belong to the currently configured embedding space.
 */
public class EmbeddingSpaceMismatchException extends ApiException {

	public EmbeddingSpaceMismatchException(String message) {
		super(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.EMBEDDING_SPACE_MISMATCH, message);
	}

	public EmbeddingSpaceMismatchException(Long documentId, String message) {
		super(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.EMBEDDING_SPACE_MISMATCH, message,
				null, Map.of("documentId", documentId));
	}
}
