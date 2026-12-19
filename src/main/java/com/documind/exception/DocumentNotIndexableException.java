package com.documind.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * A document has no stored chunks and therefore cannot be indexed or reindexed.
 */
public class DocumentNotIndexableException extends ApiException {

	public DocumentNotIndexableException(Long documentId, String reason) {
		super(HttpStatus.CONFLICT, ApiErrorCode.DOCUMENT_NOT_INDEXABLE,
				"Document " + documentId + " cannot be indexed: " + reason,
				null, Map.of("documentId", documentId));
	}
}
