package com.documind.exception;

import org.springframework.http.HttpStatus;

public class DuplicateDocumentException extends ApiException {

	public DuplicateDocumentException() {
		super(HttpStatus.CONFLICT, ApiErrorCode.DUPLICATE_DOCUMENT,
				"This PDF has already been uploaded.");
	}
}
