package com.documind.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A PDF uploaded by a user and the metadata produced by extraction.
 *
 * <p>The stored file is addressed by an application-generated {@code storageKey};
 * the original filename is display metadata only and is never used as a path.</p>
 */
@Entity
@Table(name = "documents")
public class Document extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User owner;

	@Column(name = "original_filename", nullable = false, length = 255)
	private String originalFilename;

	@Column(name = "storage_key", nullable = false, unique = true, length = 500)
	private String storageKey;

	@Column(name = "mime_type", nullable = false, length = 100)
	private String mimeType;

	@Column(name = "size_bytes", nullable = false)
	private long sizeBytes;

	@Column(nullable = false, length = 64)
	private String sha256;

	@Column(name = "page_count", nullable = false)
	private int pageCount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DocumentStatus status;

	@Column(name = "chunk_count", nullable = false)
	private int chunkCount;

	@Column(name = "error_message", length = 1000)
	private String errorMessage;

	@Column(name = "indexed_at")
	private Instant indexedAt;

	@OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<DocumentPage> pages = new ArrayList<>();

	@OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<DocumentChunk> chunks = new ArrayList<>();

	protected Document() {
	}

	public Document(User owner, String originalFilename, String storageKey, String mimeType,
			long sizeBytes, String sha256, int pageCount) {
		this.owner = owner;
		this.originalFilename = originalFilename;
		this.storageKey = storageKey;
		this.mimeType = mimeType;
		this.sizeBytes = sizeBytes;
		this.sha256 = sha256;
		this.pageCount = pageCount;
		this.status = DocumentStatus.EXTRACTED;
		this.chunkCount = 0;
	}

	public void addPage(DocumentPage page) {
		pages.add(page);
		page.setDocument(this);
	}

	public void addChunk(DocumentChunk chunk) {
		chunks.add(chunk);
	}

	/**
	 * Marks the document as having chunks and embeddings persisted.
	 * Qdrant indexing is a separate step.
	 */
	public void markEmbedded(int chunkCount) {
		if (chunkCount < 1) {
			throw new IllegalArgumentException("An embedded document must have at least one chunk.");
		}
		this.chunkCount = chunkCount;
		this.status = DocumentStatus.EMBEDDED;
		this.errorMessage = null;
	}

	/**
	 * Marks a successful Qdrant upsert.
	 */
	public void markIndexed() {
		if (chunkCount < 1) {
			throw new IllegalStateException("A document without chunks cannot be indexed.");
		}
		this.status = DocumentStatus.INDEXED;
		this.indexedAt = Instant.now();
		this.errorMessage = null;
	}

	/**
	 * Marks a failed indexing attempt. The document and its stored vectors remain so a
	 * reindex can retry without re-uploading the PDF.
	 */
	public void markFailed(String message) {
		this.status = DocumentStatus.FAILED;
		this.indexedAt = null;
		String safeMessage = message == null || message.isBlank()
				? "Document processing failed."
				: message.strip();
		this.errorMessage = safeMessage.length() > 1000
				? safeMessage.substring(0, 1000)
				: safeMessage;
	}

	public User getOwner() {
		return owner;
	}

	public String getOriginalFilename() {
		return originalFilename;
	}

	public String getStorageKey() {
		return storageKey;
	}

	public String getMimeType() {
		return mimeType;
	}

	public long getSizeBytes() {
		return sizeBytes;
	}

	public String getSha256() {
		return sha256;
	}

	public int getPageCount() {
		return pageCount;
	}

	public DocumentStatus getStatus() {
		return status;
	}

	public int getChunkCount() {
		return chunkCount;
	}

	public String getErrorMessage() {
		return errorMessage;
	}

	public Instant getIndexedAt() {
		return indexedAt;
	}

	public List<DocumentPage> getPages() {
		return pages;
	}

	public List<DocumentChunk> getChunks() {
		return chunks;
	}
}
