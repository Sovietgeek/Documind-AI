package com.documind.knowledge;

/** The location and text come from scoped storage, never from the LLM. */
public record Passage(String key, String location, String text, Long documentId, Integer pageNumber) {
    // Code and Markdown passages have line ranges instead of PDF coordinates.
    public Passage(String key, String location, String text) {
        this(key, location, text, null, null);
    }
}
