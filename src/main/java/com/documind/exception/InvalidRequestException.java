package com.documind.exception;

import org.springframework.http.HttpStatus;

public class InvalidRequestException extends ApiException {

	public InvalidRequestException(String message) {
		this(ApiErrorCode.INVALID_PAGINATION, message);
	}

	public InvalidRequestException(ApiErrorCode code, String message) {
		super(HttpStatus.BAD_REQUEST, code, message);
	}
}
