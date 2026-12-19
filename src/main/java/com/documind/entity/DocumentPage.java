package com.documind.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Extracted text for one PDF page. Page numbers are 1-based and immutable.
 */
@Entity
@Table(name = "document_pages", uniqueConstraints = {
		@UniqueConstraint(name = "uk_document_pages_document_page",
				columnNames = { "document_id", "page_number" })
})
public class DocumentPage extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "document_id", nullable = false)
	private Document document;

	@Column(name = "page_number", nullable = false)
	private int pageNumber;

	@Lob
	@Column(nullable = false, columnDefinition = "LONGTEXT")
	private String content;

	@Column(name = "character_count", nullable = false)
	private int characterCount;

	protected DocumentPage() {
	}

	public DocumentPage(int pageNumber, String content) {
		this.pageNumber = pageNumber;
		this.content = content;
		this.characterCount = content.length();
	}

	void setDocument(Document document) {
		this.document = document;
	}

	public Document getDocument() {
		return document;
	}

	public int getPageNumber() {
		return pageNumber;
	}

	public String getContent() {
		return content;
	}

	public int getCharacterCount() {
		return characterCount;
	}
}
