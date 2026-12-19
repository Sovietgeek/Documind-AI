package com.documind.chat;

import com.documind.exception.LlmException;
import com.openai.errors.OpenAIException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * Maps provider failures to stable API errors without exposing provider messages.
 *
 * <p>The OpenAI client is the only provider wired today, so its exception hierarchy is
 * classified explicitly. Unknown runtime failures are returned as {@code null} and are
 * rethrown by the caller, which keeps programming errors visible as 500 responses
 * instead of disguising them as a retryable provider outage.</p>
 */
public final class LlmFailures {

	private LlmFailures() {
	}

	/**
	 * @return a safe API exception, or {@code null} when the failure is not recognized
	 */
	public static LlmException classify(Throwable throwable) {
		Throwable cause = unwrap(throwable);
		if (isTimeout(cause)) {
			return LlmException.timeout(cause);
		}
		if (cause instanceof OpenAIServiceException serviceException) {
			int status = serviceException.statusCode();
			if (status == 408) {
				return LlmException.timeout(cause);
			}
			if (status == 429) {
				return LlmException.rateLimited(cause);
			}
			if (status >= 400 && status < 500) {
				return LlmException.configuration(cause);
			}
			return LlmException.unavailable(cause);
		}
		if (cause instanceof OpenAIIoException || cause instanceof IOException) {
			return LlmException.unavailable(cause);
		}
		if (cause instanceof OpenAIException) {
			return LlmException.unavailable(cause);
		}
		return null;
	}

	public static boolean isTimeout(Throwable throwable) {
		Throwable current = throwable;
		while (current != null) {
			if (current instanceof TimeoutException
					|| current instanceof SocketTimeoutException
					|| current instanceof HttpTimeoutException) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	private static Throwable unwrap(Throwable throwable) {
		Throwable current = throwable;
		while ((current instanceof ExecutionException || current instanceof CompletionException)
				&& current.getCause() != null) {
			current = current.getCause();
		}
		return current;
	}
}
