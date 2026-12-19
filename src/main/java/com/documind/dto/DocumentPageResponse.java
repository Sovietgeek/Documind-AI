package com.documind.dto;

import com.documind.entity.DocumentPage;

/**
 * Extracted text for one page. Page numbers are 1-based.
 */
public record DocumentPageResponse(
		int pageNumber,
		String content,
		int characterCount
) {

	public static DocumentPageResponse from(DocumentPage page) {
		return new DocumentPageResponse(
				page.getPageNumber(),
				page.getContent(),
				page.getCharacterCount());
	}
}
