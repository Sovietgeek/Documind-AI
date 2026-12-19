package com.documind.exception;

import org.springframework.http.HttpStatus;

/**
 * Safe API errors for the language-model boundary.
 *
 * <p>Provider exception messages can contain request details or credentials. Only the
 * stable code and a generic explanation are exposed to clients; the original exception
 * is retained as the cause for server-side logging.</p>
 */
public final class LlmException extends ApiException {

	private LlmException(HttpStatus status, ApiErrorCode code, String message, Throwable cause) {
		super(status, code, message, cause);
	}

	public static LlmException notConfigured() {
		return new LlmException(HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCode.LLM_NOT_CONFIGURED,
				"No chat model is configured. Set DOCUMIND_CHAT_PROVIDER=openai and "
						+ "OPENAI_API_KEY, or activate the 'openai' profile.",
				null);
	}

	public static LlmException unavailable(Throwable cause) {
		return new LlmException(HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCode.LLM_UNAVAILABLE,
				"The language model is temporarily unavailable. Try again later.", cause);
	}

	public static LlmException timeout(Throwable cause) {
		return new LlmException(HttpStatus.GATEWAY_TIMEOUT, ApiErrorCode.LLM_TIMEOUT,
				"The language model did not respond in time. Try again later.", cause);
	}

	public static LlmException rateLimited(Throwable cause) {
		return new LlmException(HttpStatus.TOO_MANY_REQUESTS, ApiErrorCode.LLM_RATE_LIMITED,
				"The language model rate limit was reached. Try again later.", cause);
	}

	public static LlmException configuration(Throwable cause) {
		return new LlmException(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.LLM_CONFIGURATION_ERROR,
				"The language model is not configured correctly. Check the provider, model, "
						+ "and API key.",
				cause);
	}

	public static LlmException invalidResponse() {
		return new LlmException(HttpStatus.BAD_GATEWAY, ApiErrorCode.LLM_INVALID_RESPONSE,
				"The language model returned an empty or invalid response.", null);
	}
}
