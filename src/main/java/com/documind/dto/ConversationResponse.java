package com.documind.dto;

import com.documind.entity.Conversation;

import java.time.Instant;

/**
 * Summary of one document-scoped chat session.
 *
 * @param id           conversation ID
 * @param title        display title
 * @param documentId   document ID; {@code null} if the document was deleted
 * @param documentName snapshotted original filename
 * @param createdAt    UTC creation time
 * @param updatedAt    last message time
 */
public record ConversationResponse(
		Long id,
		String title,
		Long documentId,
		String documentName,
		Instant createdAt,
		Instant updatedAt
) {

	public static ConversationResponse from(Conversation conversation) {
		return new ConversationResponse(
				conversation.getId(),
				conversation.getTitle(),
				conversation.getDocument() == null ? null : conversation.getDocument().getId(),
				conversation.getDocumentName(),
				conversation.getCreatedAt(),
				conversation.getUpdatedAt());
	}
}
