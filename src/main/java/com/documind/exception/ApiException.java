package com.documind.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Base class for failures that are safe to expose to API clients.
 */
public class ApiException extends RuntimeException {

	private final HttpStatus status;
	private final ApiErrorCode code;
	private final Map<String, Object> properties;

	public ApiException(HttpStatus status, ApiErrorCode code, String message) {
		this(status, code, message, null, Map.of());
	}

	public ApiException(HttpStatus status, ApiErrorCode code, String message, Throwable cause) {
		this(status, code, message, cause, Map.of());
	}

	public ApiException(HttpStatus status, ApiErrorCode code, String message,
			Throwable cause, Map<String, Object> properties) {
		super(message, cause);
		this.status = status;
		this.code = code;
		this.properties = Map.copyOf(properties);
	}

	public HttpStatus getStatus() {
		return status;
	}

	public ApiErrorCode getCode() {
		return code;
	}

	/**
	 * Extra RFC 9457 problem-detail properties, such as the affected document ID.
	 */
	public Map<String, Object> getProperties() {
		return properties;
	}
}
