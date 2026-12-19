package com.documind.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Stable pagination envelope that does not expose Spring's Page implementation.
 */
public record PageResponse<T>(
		List<T> content,
		int page,
		int size,
		long totalElements,
		int totalPages
) {

	public static <T> PageResponse<T> from(Page<T> page) {
		return new PageResponse<>(
				page.getContent(),
				page.getNumber(),
				page.getSize(),
				page.getTotalElements(),
				page.getTotalPages());
	}
}
