package com.documind.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * A non-transport failure while writing to Qdrant. The document is marked FAILED and
 * can be reindexed after the cause is fixed.
 */
public class VectorIndexingException extends ApiException {

	public VectorIndexingException(Long documentId, Throwable cause) {
		super(HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.VECTOR_INDEXING_FAILED,
				"Document " + documentId + " could not be indexed. Retry the reindex endpoint "
						+ "after checking the server logs.",
				cause, Map.of("documentId", documentId));
	}
}
