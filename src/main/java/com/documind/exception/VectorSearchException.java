package com.documind.exception;

import org.springframework.http.HttpStatus;

/**
 * Qdrant accepted the connection but rejected the search request.
 */
public class VectorSearchException extends ApiException {

	public VectorSearchException(Throwable cause) {
		super(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.VECTOR_SEARCH_FAILED,
				"Vector search failed. Check the server logs for details.", cause);
	}
}
