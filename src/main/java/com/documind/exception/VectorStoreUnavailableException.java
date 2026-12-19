package com.documind.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Qdrant could not be reached, or the request timed out.
 */
public class VectorStoreUnavailableException extends ApiException {

	public VectorStoreUnavailableException(Throwable cause) {
		super(HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCode.VECTOR_STORE_UNAVAILABLE,
				"The vector store is temporarily unavailable. Try again later.", cause);
	}

	public VectorStoreUnavailableException(Long documentId, Throwable cause) {
		super(HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCode.VECTOR_STORE_UNAVAILABLE,
				"Document " + documentId + " could not be indexed because the vector store is "
						+ "temporarily unavailable. Retry the reindex endpoint later.",
				cause, Map.of("documentId", documentId));
	}
}
