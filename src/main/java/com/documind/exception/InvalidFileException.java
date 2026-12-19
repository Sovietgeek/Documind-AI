package com.documind.exception;

import org.springframework.http.HttpStatus;

public class InvalidFileException extends ApiException {

	public InvalidFileException(ApiErrorCode code, String message) {
		super(HttpStatus.BAD_REQUEST, code, message);
	}
}
