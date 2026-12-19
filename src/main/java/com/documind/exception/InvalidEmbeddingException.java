package com.documind.exception;

import org.springframework.http.HttpStatus;

/**
 * The provider returned malformed vector data (null, non-finite, or all-zero).
 */
public class InvalidEmbeddingException extends ApiException {

	public InvalidEmbeddingException(String message) {
		super(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.EMBEDDING_INVALID_VECTOR, message);
	}
}
