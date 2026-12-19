package com.documind.exception;

import org.springframework.http.HttpStatus;

public class DocumentNotFoundException extends ApiException {

	public DocumentNotFoundException(Long id) {
		super(HttpStatus.NOT_FOUND, ApiErrorCode.DOCUMENT_NOT_FOUND,
				"Document " + id + " was not found.");
	}
}
