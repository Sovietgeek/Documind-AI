package com.documind.vector;

import com.documind.entity.Document;
import com.documind.exception.DocumentNotFoundException;
import com.documind.repository.DocumentRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Short read-only transaction that loads a document and all of its chunks/embeddings.
 *
 * <p>This is a separate bean so the indexing service can call it through a Spring proxy.
 * The transaction ends before any Qdrant network call starts.</p>
 */
@Component
public class DocumentIndexingSourceLoader {

	private final DocumentRepository documentRepository;

	public DocumentIndexingSourceLoader(DocumentRepository documentRepository) {
		this.documentRepository = documentRepository;
	}

	@Transactional(readOnly = true)
	public Document load(Long documentId, Long ownerId) {
		Document document = documentRepository.findIndexingSourceById(documentId)
				.orElseThrow(() -> new DocumentNotFoundException(documentId));
		if (!document.getOwner().getId().equals(ownerId)) {
			throw new DocumentNotFoundException(documentId);
		}
		return document;
	}
}
