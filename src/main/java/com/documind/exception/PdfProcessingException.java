package com.documind.exception;

import org.springframework.http.HttpStatus;

/**
 * A valid upload that cannot be turned into usable text.
 */
public class PdfProcessingException extends ApiException {

	public PdfProcessingException(ApiErrorCode code, String message) {
		super(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
	}
}
