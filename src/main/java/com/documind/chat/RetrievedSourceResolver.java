package com.documind.chat;

import com.documind.dto.RetrievedChunkResponse;
import com.documind.entity.Document;
import com.documind.entity.DocumentChunk;
import com.documind.entity.DocumentStatus;
import com.documind.repository.DocumentChunkRepository;
import com.documind.security.CurrentUserProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Replaces Qdrant-provided citation metadata with authoritative MySQL data.
 *
 * <p>Qdrant decides which chunks are relevant, but it is a derived index. Before an
 * answer is built or a citation is persisted, each hit is matched to its MySQL chunk by
 * ID and checked against the expected document, owner, page number, chunk index, point
 * ID, and content hash. The prompt and API use the MySQL filename, page, content, and
 * chunk ID. A mismatch is dropped and logged, so stale or tampered payloads cannot
 * produce a wrong page reference.</p>
 */
@Component
public class RetrievedSourceResolver {

	private static final Logger log = LoggerFactory.getLogger(RetrievedSourceResolver.class);

	private final DocumentChunkRepository chunkRepository;
	private final CurrentUserProvider currentUserProvider;

	public RetrievedSourceResolver(DocumentChunkRepository chunkRepository,
			CurrentUserProvider currentUserProvider) {
		this.chunkRepository = chunkRepository;
		this.currentUserProvider = currentUserProvider;
	}

	public List<RetrievedChunkResponse> resolve(Long documentId,
			List<RetrievedChunkResponse> hits) {
		if (hits.isEmpty()) {
			return List.of();
		}
		Long ownerId = currentUserProvider.currentUser().getId();
		List<Long> chunkIds = hits.stream()
				.map(RetrievedChunkResponse::chunkId)
				.filter(Objects::nonNull)
				.toList();
		if (chunkIds.isEmpty()) {
			log.warn("Retrieval returned no MySQL chunk IDs for document {}.", documentId);
			return List.of();
		}

		Map<Long, DocumentChunk> chunks = chunkRepository.findWithDocumentByIdIn(chunkIds)
				.stream()
				.collect(Collectors.toMap(DocumentChunk::getId, Function.identity()));

		List<RetrievedChunkResponse> resolved = new ArrayList<>(hits.size());
		int rank = 1;
		for (RetrievedChunkResponse hit : hits) {
			DocumentChunk chunk = hit.chunkId() == null ? null : chunks.get(hit.chunkId());
			if (!isAuthoritative(hit, chunk, documentId, ownerId)) {
				continue;
			}
			Document document = chunk.getDocument();
			resolved.add(new RetrievedChunkResponse(
					rank++,
					chunk.getQdrantPointId(),
					document.getId(),
					chunk.getId(),
					chunk.getChunkIndex(),
					chunk.getPageNumber(),
					document.getOriginalFilename(),
					chunk.getContent(),
					hit.score(),
					hit.distance(),
					chunk.getTokenCount(),
					chunk.getContentHash(),
					hit.embeddingSpace()));
		}
		if (resolved.size() != hits.size()) {
			log.warn("Dropped {} retrieved chunk(s) that did not match MySQL for document {}.",
					hits.size() - resolved.size(), documentId);
		}
		return List.copyOf(resolved);
	}

	private boolean isAuthoritative(RetrievedChunkResponse hit, DocumentChunk chunk,
			Long documentId, Long ownerId) {
		if (chunk == null || chunk.getDocument() == null) {
			log.warn("Retrieved chunk {} is missing from MySQL.", hit.chunkId());
			return false;
		}
		Document document = chunk.getDocument();
		if (!Objects.equals(document.getId(), documentId)
				|| !Objects.equals(document.getId(), hit.documentId())
				|| !Objects.equals(document.getOwner().getId(), ownerId)) {
			log.warn("Retrieved chunk {} belongs to a different document or owner.",
					chunk.getId());
			return false;
		}
		if (document.getStatus() != DocumentStatus.INDEXED) {
			log.warn("Document {} is no longer INDEXED; dropping retrieved chunk {}.",
					document.getId(), chunk.getId());
			return false;
		}
		if (chunk.getPageNumber() != hit.pageNumber()
				|| chunk.getChunkIndex() != hit.chunkIndex()) {
			log.warn("Retrieved chunk {} has page/index metadata that differs from MySQL.",
					chunk.getId());
			return false;
		}
		if (hit.pointId() != null && !hit.pointId().equals(chunk.getQdrantPointId())) {
			log.warn("Retrieved chunk {} has a different Qdrant point ID in MySQL.",
					chunk.getId());
			return false;
		}
		if (hit.contentHash() != null && !hit.contentHash().equals(chunk.getContentHash())) {
			log.warn("Retrieved chunk {} has a different content hash in MySQL.",
					chunk.getId());
			return false;
		}
		return true;
	}
}
