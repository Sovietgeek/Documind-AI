package com.documind.exception;

import org.springframework.http.HttpStatus;

/**
 * The provider returned a vector that does not match the configured Qdrant size.
 * This is a server-side configuration incompatibility, not a client error.
 */
public class EmbeddingDimensionException extends ApiException {

	public EmbeddingDimensionException(String message) {
		super(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.EMBEDDING_DIMENSION_MISMATCH, message);
	}
}
