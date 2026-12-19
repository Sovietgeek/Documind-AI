package com.documind.chat;

/**
 * Deterministic conversation titles. Titles are display metadata only; they never affect
 * retrieval or citation resolution.
 */
final class ConversationTitles {

	static final int MAX_LENGTH = 200;

	private ConversationTitles() {
	}

	static String fromQuestion(String question) {
		String normalized = normalize(question);
		if (normalized.isEmpty()) {
			return "New conversation";
		}
		return truncate(normalized);
	}

	static String fromRequest(String title, String documentName) {
		String normalized = normalize(title);
		if (normalized.isEmpty()) {
			return truncate("Chat about " + (documentName == null ? "document" : documentName));
		}
		return truncate(normalized);
	}

	private static String normalize(String value) {
		if (value == null) {
			return "";
		}
		return value.strip().replaceAll("\\s+", " ");
	}

	private static String truncate(String value) {
		if (value.length() <= MAX_LENGTH) {
			return value;
		}
		return value.substring(0, MAX_LENGTH - 3) + "...";
	}
}
