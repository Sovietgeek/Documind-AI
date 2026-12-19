package com.documind.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * A source snapshot attached to one assistant message.
 *
 * <p>The chunk and document links are nullable so historical citations remain readable
 * if a document or chunk is deleted later. Page number, document name, chunk index,
 * snippet, score, and point ID are copied at answer time and never regenerated from the
 * language model.</p>
 */
@Entity
@Table(name = "message_citations")
public class MessageCitation extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "message_id", nullable = false)
	private Message message;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "chunk_id")
	private DocumentChunk chunk;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "document_id")
	private Document document;

	@Column(name = "document_name", nullable = false, length = 255)
	private String documentName;

	@Column(name = "page_number", nullable = false)
	private int pageNumber;

	@Column(name = "chunk_index", nullable = false)
	private int chunkIndex;

	@Column(name = "source_rank", nullable = false)
	private int sourceRank;

	@Column(nullable = false, precision = 7, scale = 6)
	private BigDecimal score;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String snippet;

	@Column(nullable = false)
	private boolean cited;

	@Column(name = "qdrant_point_id", length = 36)
	private String qdrantPointId;

	@Column(name = "content_hash", length = 64)
	private String contentHash;

	protected MessageCitation() {
	}

	public MessageCitation(DocumentChunk chunk, Document document, String documentName,
			int pageNumber, int chunkIndex, int sourceRank, BigDecimal score,
			String snippet, boolean cited, String qdrantPointId, String contentHash) {
		if (documentName == null || documentName.isBlank()) {
			throw new IllegalArgumentException("A citation needs a document name.");
		}
		if (pageNumber < 1) {
			throw new IllegalArgumentException("Page numbers are 1-based.");
		}
		if (chunkIndex < 0) {
			throw new IllegalArgumentException("Chunk index cannot be negative.");
		}
		if (sourceRank < 1) {
			throw new IllegalArgumentException("Source rank is 1-based.");
		}
		if (score == null || snippet == null || snippet.isBlank()) {
			throw new IllegalArgumentException("A citation needs a score and a snippet.");
		}
		this.chunk = chunk;
		this.document = document;
		this.documentName = documentName;
		this.pageNumber = pageNumber;
		this.chunkIndex = chunkIndex;
		this.sourceRank = sourceRank;
		this.score = score;
		this.snippet = snippet;
		this.cited = cited;
		this.qdrantPointId = qdrantPointId;
		this.contentHash = contentHash;
	}

	void setMessage(Message message) {
		this.message = message;
	}

	public Message getMessage() {
		return message;
	}

	public DocumentChunk getChunk() {
		return chunk;
	}

	public Document getDocument() {
		return document;
	}

	public String getDocumentName() {
		return documentName;
	}

	public int getPageNumber() {
		return pageNumber;
	}

	public int getChunkIndex() {
		return chunkIndex;
	}

	public int getSourceRank() {
		return sourceRank;
	}

	public BigDecimal getScore() {
		return score;
	}

	public String getSnippet() {
		return snippet;
	}

	public boolean isCited() {
		return cited;
	}

	public String getQdrantPointId() {
		return qdrantPointId;
	}

	public String getContentHash() {
		return contentHash;
	}
}
