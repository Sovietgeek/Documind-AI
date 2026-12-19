package com.documind.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A page-local text chunk with stable citation and vector metadata.
 *
 * <p>The chunk index is 0-based across the whole document, while the page number
 * remains the original 1-based PDF page. Chunks never span page boundaries so a
 * citation always points at exactly one source page.</p>
 */
@Entity
@Table(name = "document_chunks", uniqueConstraints = {
		@UniqueConstraint(name = "uk_document_chunks_document_index",
				columnNames = { "document_id", "chunk_index" }),
		@UniqueConstraint(name = "uk_document_chunks_point_id",
				columnNames = { "qdrant_point_id" })
})
public class DocumentChunk extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "document_id", nullable = false)
	private Document document;

	@Column(name = "chunk_index", nullable = false)
	private int chunkIndex;

	@Column(name = "page_number", nullable = false)
	private int pageNumber;

	@Lob
	@Column(nullable = false, columnDefinition = "LONGTEXT")
	private String content;

	@Column(name = "token_count", nullable = false)
	private int tokenCount;

	@Column(name = "character_count", nullable = false)
	private int characterCount;

	@Column(name = "content_hash", nullable = false, length = 64)
	private String contentHash;

	@Column(name = "qdrant_point_id", nullable = false, unique = true, length = 36)
	private String qdrantPointId;

	@OneToOne(mappedBy = "chunk", cascade = CascadeType.ALL, orphanRemoval = true,
			fetch = FetchType.LAZY)
	private DocumentChunkEmbedding embedding;

	protected DocumentChunk() {
	}

	public DocumentChunk(Document document, int chunkIndex, int pageNumber, String content,
			int tokenCount, int characterCount, String contentHash, String qdrantPointId) {
		if (chunkIndex < 0) {
			throw new IllegalArgumentException("Chunk index cannot be negative.");
		}
		if (pageNumber < 1) {
			throw new IllegalArgumentException("Page numbers are 1-based.");
		}
		if (content == null || content.isBlank()) {
			throw new IllegalArgumentException("Chunk content cannot be blank.");
		}
		this.document = document;
		this.chunkIndex = chunkIndex;
		this.pageNumber = pageNumber;
		this.content = content;
		this.tokenCount = tokenCount;
		this.characterCount = characterCount;
		this.contentHash = contentHash;
		this.qdrantPointId = qdrantPointId;
	}

	public void attachEmbedding(DocumentChunkEmbedding embedding) {
		this.embedding = embedding;
		embedding.setChunk(this);
	}

	public Document getDocument() {
		return document;
	}

	public int getChunkIndex() {
		return chunkIndex;
	}

	public int getPageNumber() {
		return pageNumber;
	}

	public String getContent() {
		return content;
	}

	public int getTokenCount() {
		return tokenCount;
	}

	public int getCharacterCount() {
		return characterCount;
	}

	public String getContentHash() {
		return contentHash;
	}

	public String getQdrantPointId() {
		return qdrantPointId;
	}

	public DocumentChunkEmbedding getEmbedding() {
		return embedding;
	}
}
