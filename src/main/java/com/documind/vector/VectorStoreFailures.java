package com.documind.vector;

import io.grpc.Status;
import io.grpc.StatusException;
import io.grpc.StatusRuntimeException;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

/**
 * Classifies failures raised by Spring AI or the Qdrant client.
 *
 * <p>Only transport-level failures become a 503. A malformed filter, a dimension
 * mismatch, or a programming error must stay a 500 so it is not hidden behind a
 * retryable status code.</p>
 */
public final class VectorStoreFailures {

	private VectorStoreFailures() {
	}

	public static boolean isUnavailable(Throwable throwable) {
		Throwable current = throwable;
		while (current != null) {
			if (current instanceof StatusRuntimeException statusRuntimeException) {
				return isUnavailable(statusRuntimeException.getStatus().getCode());
			}
			if (current instanceof StatusException statusException) {
				return isUnavailable(statusException.getStatus().getCode());
			}
			if (current instanceof ConnectException || current instanceof TimeoutException) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	private static boolean isUnavailable(Status.Code code) {
		return code == Status.Code.UNAVAILABLE || code == Status.Code.DEADLINE_EXCEEDED;
	}
}
