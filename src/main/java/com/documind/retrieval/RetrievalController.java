package com.documind.retrieval;

import com.documind.dto.RetrievalResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only retrieval endpoints. Phase 4 returns ranked chunks only; Phase 5 will use
 * the same retrieval service to build an LLM prompt.
 */
@RestController
@RequestMapping("/api/v1")
public class RetrievalController {

	private final RetrievalService retrievalService;

	public RetrievalController(RetrievalService retrievalService) {
		this.retrievalService = retrievalService;
	}

	@GetMapping("/documents/{id}/search")
	public RetrievalResponse searchDocument(@PathVariable Long id,
			@RequestParam String query,
			@RequestParam(required = false) Integer topK) {
		return retrievalService.search(query, id, topK);
	}

	@GetMapping("/search")
	public RetrievalResponse search(@RequestParam String query,
			@RequestParam(required = false) Long documentId,
			@RequestParam(required = false) Integer topK) {
		return retrievalService.search(query, documentId, topK);
	}
}
