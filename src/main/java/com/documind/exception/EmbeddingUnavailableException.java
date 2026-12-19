package com.documind.exception;

import org.springframework.http.HttpStatus;

/**
 * The embedding provider could not be reached or returned a provider-level error.
 */
public class EmbeddingUnavailableException extends ApiException {

	public EmbeddingUnavailableException(Throwable cause) {
		super(HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCode.EMBEDDING_UNAVAILABLE,
				"Embedding generation is temporarily unavailable. Try again later.", cause);
	}
}
