package com.documind.controller;

import com.documind.dto.DocumentChunkResponse;
import com.documind.dto.DocumentIndexStatusResponse;
import com.documind.dto.DocumentPageResponse;
import com.documind.dto.DocumentResponse;
import com.documind.dto.PageResponse;
import com.documind.exception.InvalidRequestException;
import com.documind.service.DocumentService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

	private static final int MAX_PAGE_SIZE = 100;

	private final DocumentService documentService;

	public DocumentController(DocumentService documentService) {
		this.documentService = documentService;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<DocumentResponse> upload(@RequestPart("file") MultipartFile file) {
		DocumentResponse response = documentService.upload(file);
		return ResponseEntity
				.created(URI.create("/api/v1/documents/" + response.id()))
				.body(response);
	}

	@GetMapping
	public PageResponse<DocumentResponse> list(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		Pageable pageable = pageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
		return documentService.list(pageable);
	}

	@GetMapping("/{id}")
	public DocumentResponse get(@PathVariable Long id) {
		return documentService.get(id);
	}

	/** PDF.js fetches these bytes only when the reader opens a source. */
	@GetMapping(value = "/{id}/original", produces = MediaType.APPLICATION_PDF_VALUE)
	public ResponseEntity<byte[]> original(@PathVariable Long id) {
		return ResponseEntity.ok()
				.cacheControl(org.springframework.http.CacheControl.noStore())
				.header("Content-Disposition", "attachment; filename=\"document.pdf\"")
				.body(documentService.originalPdf(id));
	}

	@GetMapping("/{id}/pages")
	public PageResponse<DocumentPageResponse> pages(
			@PathVariable Long id,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		Pageable pageable = pageable(page, size, Sort.by(Sort.Direction.ASC, "pageNumber"));
		return documentService.pages(id, pageable);
	}

	@GetMapping("/{id}/chunks")
	public PageResponse<DocumentChunkResponse> chunks(
			@PathVariable Long id,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		Pageable pageable = pageable(page, size, Sort.by(Sort.Direction.ASC, "chunkIndex"));
		return documentService.chunks(id, pageable);
	}

	/**
	 * Rebuilds the Qdrant index from the vectors already stored in MySQL. Safe to call
	 * repeatedly; old points are replaced, not duplicated.
	 */
	@PostMapping("/{id}/reindex")
	public DocumentResponse reindex(@PathVariable Long id) {
		return documentService.reindex(id);
	}

	/**
	 * Diagnostic comparison of the MySQL chunk count and the Qdrant point count.
	 */
	@GetMapping("/{id}/index-status")
	public DocumentIndexStatusResponse indexStatus(@PathVariable Long id) {
		return documentService.indexStatus(id);
	}

	private Pageable pageable(int page, int size, Sort sort) {
		if (page < 0) {
			throw new InvalidRequestException("Page number must be zero or greater.");
		}
		if (size < 1 || size > MAX_PAGE_SIZE) {
			throw new InvalidRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
		}
		return PageRequest.of(page, size, sort);
	}
}
