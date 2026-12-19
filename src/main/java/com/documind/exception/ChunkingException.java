package com.documind.exception;

import org.springframework.http.HttpStatus;

/**
 * A valid document whose text cannot be split into usable chunks.
 */
public class ChunkingException extends ApiException {

	public ChunkingException(ApiErrorCode code, String message) {
		super(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
	}
}
