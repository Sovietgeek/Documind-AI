package com.documind.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One document-scoped chat session.
 *
 * <p>Phase 6 deliberately scopes a conversation to exactly one document. That makes
 * retrieval and history filtering unambiguous: every question in the session searches
 * only the document the session was created for. The document name is snapshotted so
 * history remains readable if the document is later removed.</p>
 */
@Entity
@Table(name = "conversations")
public class Conversation extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User owner;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "document_id")
	private Document document;

	@Column(name = "document_name", nullable = false, length = 255)
	private String documentName;

	@Column(nullable = false, length = 200)
	private String title;

	protected Conversation() {
	}

	public Conversation(User owner, Document document, String title) {
		if (owner == null || document == null) {
			throw new IllegalArgumentException("A conversation needs an owner and a document.");
		}
		if (title == null || title.isBlank()) {
			throw new IllegalArgumentException("A conversation title cannot be blank.");
		}
		if (title.length() > 200) {
			throw new IllegalArgumentException("A conversation title cannot exceed 200 characters.");
		}
		this.owner = owner;
		this.document = document;
		this.documentName = document.getOriginalFilename();
		this.title = title;
	}

	/**
	 * Marks the conversation as active after a message is appended.
	 */
	public void recordActivity() {
		touch();
	}

	public User getOwner() {
		return owner;
	}

	public Document getDocument() {
		return document;
	}

	public String getDocumentName() {
		return documentName;
	}

	public String getTitle() {
		return title;
	}
}
