package com.documind.exception;

import com.documind.entity.DocumentStatus;
import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Retrieval was requested for a document that has not finished indexing.
 */
public class DocumentNotIndexedException extends ApiException {

	public DocumentNotIndexedException(Long documentId, DocumentStatus status) {
		super(HttpStatus.CONFLICT, ApiErrorCode.DOCUMENT_NOT_INDEXED,
				"Document " + documentId + " is not indexed (status " + status + ").",
				null, Map.of("documentId", documentId, "documentStatus", status.name()));
	}
}
