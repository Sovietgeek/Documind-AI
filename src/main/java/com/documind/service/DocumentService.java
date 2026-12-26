package com.documind.service;

import com.documind.chunking.ChunkDraft;
import com.documind.chunking.ChunkingService;
import com.documind.config.EmbeddingProperties;
import com.documind.dto.DocumentChunkResponse;
import com.documind.dto.DocumentIndexStatusResponse;
import com.documind.dto.DocumentPageResponse;
import com.documind.dto.DocumentResponse;
import com.documind.dto.PageResponse;
import com.documind.embedding.EmbeddingService;
import com.documind.entity.Document;
import com.documind.entity.DocumentChunk;
import com.documind.entity.DocumentChunkEmbedding;
import com.documind.entity.DocumentPage;
import com.documind.entity.DocumentStatus;
import com.documind.entity.User;
import com.documind.exception.DocumentNotFoundException;
import com.documind.exception.DuplicateDocumentException;
import com.documind.exception.ApiException;
import com.documind.exception.ApiErrorCode;
import org.springframework.http.HttpStatus;
import com.documind.repository.DocumentChunkRepository;
import com.documind.repository.DocumentPageRepository;
import com.documind.repository.DocumentRepository;
import com.documind.security.CurrentUserProvider;
import com.documind.storage.FileStorage;
import com.documind.util.Hashing;
import com.documind.vector.VectorIndexingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.concurrent.Semaphore;

/**
 * Coordinates validation, PDF extraction, chunking, embedding, file storage, and
 * metadata persistence.
 *
 * <p>Ingestion is synchronous. Embedding calls happen between short database
 * transactions, so no transaction is held open during PDF parsing or provider I/O.
 * The file is written only after validation, extraction, chunking, and embedding
 * succeed, and is removed again if persistence fails.</p>
 */
@Service
public class DocumentService {

	private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

	private final DocumentRepository documentRepository;
	private final DocumentPageRepository pageRepository;
	private final DocumentChunkRepository chunkRepository;
	private final PdfUploadValidator uploadValidator;
	private final PdfExtractionService extractionService;
	private final ChunkingService chunkingService;
	private final EmbeddingService embeddingService;
	private final VectorIndexingService indexingService;
	private final FileStorage fileStorage;
	private final CurrentUserProvider currentUserProvider;
	private final EmbeddingProperties embeddingProperties;

	public DocumentService(DocumentRepository documentRepository,
			DocumentPageRepository pageRepository,
			DocumentChunkRepository chunkRepository,
			PdfUploadValidator uploadValidator,
			PdfExtractionService extractionService,
			ChunkingService chunkingService,
			EmbeddingService embeddingService,
			VectorIndexingService indexingService,
			FileStorage fileStorage,
			CurrentUserProvider currentUserProvider,
			EmbeddingProperties embeddingProperties) {
		this.documentRepository = documentRepository;
		this.pageRepository = pageRepository;
		this.chunkRepository = chunkRepository;
		this.uploadValidator = uploadValidator;
		this.extractionService = extractionService;
		this.chunkingService = chunkingService;
		this.embeddingService = embeddingService;
		this.indexingService = indexingService;
		this.fileStorage = fileStorage;
		this.currentUserProvider = currentUserProvider;
		this.embeddingProperties = embeddingProperties;
	}

	// Fail fast before materializing another upload. The queue worker has its own single slot.
	private final Semaphore directUploads = new Semaphore(2);

	public DocumentResponse upload(MultipartFile file) {
		if (!directUploads.tryAcquire()) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCode.PROCESSING_BUSY,
					"PDF processing is busy. Please try again shortly.");
		}
		try {
			return processValidated(uploadValidator.validate(file));
		} finally {
			directUploads.release();
		}
	}

	// The background worker receives validated bytes after the multipart request has closed.
	public DocumentResponse processValidated(PdfUploadValidator.ValidatedPdfFile validated) {
		User owner = currentUserProvider.currentUser();
		String sha256 = Hashing.sha256Hex(validated.bytes());
		if (documentRepository.existsByOwnerIdAndSha256(owner.getId(), sha256)) {
			throw new DuplicateDocumentException();
		}

		PdfExtractionService.ExtractedPdf extracted = extractionService.extract(validated.bytes());

		List<ChunkDraft> chunks = chunkingService.chunk(extracted.pages().stream()
				.map(page -> new ChunkingService.PageText(page.pageNumber(), page.content()))
				.toList());
		List<EmbeddingService.EmbeddedChunk> embeddedChunks = embeddingService.embed(chunks);

		String storageKey = fileStorage.store(validated.bytes());

		Document saved;
		try {
			Document document = new Document(
					owner,
					validated.filename(),
					storageKey,
					validated.mimeType(),
					validated.bytes().length,
					sha256,
					extracted.pageCount());

			for (PdfExtractionService.ExtractedPage page : extracted.pages()) {
				document.addPage(new DocumentPage(page.pageNumber(), page.content()));
			}

			for (EmbeddingService.EmbeddedChunk embedded : embeddedChunks) {
				ChunkDraft draft = embedded.chunk();
				DocumentChunk chunk = new DocumentChunk(
						document,
						draft.chunkIndex(),
						draft.pageNumber(),
						draft.content(),
						draft.tokenCount(),
						draft.characterCount(),
						draft.contentHash(),
						draft.qdrantPointId());
				chunk.attachEmbedding(new DocumentChunkEmbedding(
						embeddingService.provider(),
						embeddingService.model(),
						embeddingService.dimensions(),
						embedded.vector(),
						embedded.vectorHash()));
				document.addChunk(chunk);
			}

			document.markEmbedded(embeddedChunks.size());
			saved = documentRepository.saveAndFlush(document);
		}
		catch (DataIntegrityViolationException exception) {
			deleteQuietly(storageKey);
			throw new DuplicateDocumentException();
		}
		catch (RuntimeException exception) {
			deleteQuietly(storageKey);
			throw exception;
		}

		// The file and MySQL rows stay in place if Qdrant is unavailable. The document
		// is marked FAILED and can be retried with POST /documents/{id}/reindex.
		indexingService.indexDocument(saved);

		Document indexed = documentRepository.findById(saved.getId()).orElse(saved);
		return DocumentResponse.from(indexed);
	}

	/**
	 * Rebuilds the Qdrant points for a document from the vectors already stored in
	 * MySQL. This is idempotent: the document's old points are deleted first.
	 */
	public DocumentResponse reindex(Long documentId) {
		User owner = currentUserProvider.currentUser();
		documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));

		indexingService.reindex(documentId, owner.getId());

		Document document = documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));
		return DocumentResponse.from(document);
	}

	/**
	 * Compares the MySQL chunk count with the number of Qdrant points for the document.
	 */
	public DocumentIndexStatusResponse indexStatus(Long documentId) {
		User owner = currentUserProvider.currentUser();
		Document document = documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));

		long pointCount = indexingService.countPoints(documentId, owner.getId());
		boolean consistent = document.getStatus() == DocumentStatus.INDEXED
				&& pointCount == document.getChunkCount();

		return new DocumentIndexStatusResponse(
				documentId,
				document.getStatus(),
				document.getChunkCount(),
				pointCount,
				embeddingProperties.collectionName(),
				embeddingProperties.embeddingSpace(),
				consistent,
				document.getIndexedAt());
	}

	@Transactional(readOnly = true)
	public PageResponse<DocumentResponse> list(Pageable pageable) {
		User owner = currentUserProvider.currentUser();
		Page<DocumentResponse> documents = documentRepository
				.findAllByOwnerId(owner.getId(), pageable)
				.map(DocumentResponse::from);
		return PageResponse.from(documents);
	}

	@Transactional(readOnly = true)
	public DocumentResponse get(Long documentId) {
		return DocumentResponse.from(ownedDocument(documentId));
	}

	/** Read only the stored original. A browser supplies an ID, never a disk path. */
	public byte[] originalPdf(Long documentId) {
		return fileStorage.read(ownedDocument(documentId).getStorageKey());
	}

	private Document ownedDocument(Long documentId) {
		// A missing document and another user's document both return 404.
		long ownerId = currentUserProvider.currentUser().getId();
		return documentRepository.findByIdAndOwnerId(documentId, ownerId)
				.orElseThrow(() -> new DocumentNotFoundException(documentId));
	}

	@Transactional(readOnly = true)
	public PageResponse<DocumentPageResponse> pages(Long documentId, Pageable pageable) {
		User owner = currentUserProvider.currentUser();
		documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));

		Page<DocumentPageResponse> pages = pageRepository
				.findAllByDocumentId(documentId, pageable)
				.map(DocumentPageResponse::from);
		return PageResponse.from(pages);
	}

	@Transactional(readOnly = true)
	public PageResponse<DocumentChunkResponse> chunks(Long documentId, Pageable pageable) {
		User owner = currentUserProvider.currentUser();
		documentRepository.findByIdAndOwnerId(documentId, owner.getId())
				.orElseThrow(() -> new DocumentNotFoundException(documentId));

		Page<DocumentChunkResponse> chunks = chunkRepository
				.findAllByDocumentId(documentId, pageable)
				.map(DocumentChunkResponse::from);
		return PageResponse.from(chunks);
	}

	private void deleteQuietly(String storageKey) {
		try {
			fileStorage.delete(storageKey);
		}
		catch (RuntimeException cleanupFailure) {
			log.error("Could not remove stored file after a failed upload: {}", storageKey, cleanupFailure);
		}
	}
}
