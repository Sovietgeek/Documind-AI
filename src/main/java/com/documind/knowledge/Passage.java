package com.documind.knowledge;

/** The location and text come from scoped storage, never from the LLM. */
public record Passage(String key, String location, String text) {}
