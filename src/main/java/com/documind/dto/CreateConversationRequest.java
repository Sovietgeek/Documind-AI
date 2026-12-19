package com.documind.dto;

/**
 * Optional body when creating a named chat session for a document.
 *
 * @param title display title; when blank, a title is derived from the document name
 */
public record CreateConversationRequest(String title) {
}
