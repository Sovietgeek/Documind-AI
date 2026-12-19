package com.documind.dto;

import com.documind.entity.MessageCitation;

import java.util.List;

/**
 * One source offered to the language model and, when cited, referenced by the answer.
 *
 * <p>Every location field comes from the authoritative MySQL chunk row, not from the
 * model or from free-form Qdrant metadata. {@code chunkId} links the citation to the
 * retrieved chunk; {@code pointId} links it to the vector point.</p>
 *
 * @param rank         1-based source number used in the answer, for example {@code [1]}
 * @param chunkId      MySQL chunk ID; {@code null} for history after chunk deletion
 * @param pointId      Qdrant point UUID; {@code null} for history after chunk deletion
 * @param documentId   source document; {@code null} for history after document deletion
 * @param documentName original PDF filename
 * @param pageNumber   1-based source PDF page
 * @param chunkIndex   0-based chunk order within the document
 * @param score        cosine similarity; higher is more similar
 * @param snippet      bounded excerpt of the retrieved chunk
 * @param cited        whether the validated answer referenced this rank
 */
public record ChatCitationResponse(
		int rank,
		Long chunkId,
		String pointId,
		Long documentId,
		String documentName,
		int pageNumber,
		int chunkIndex,
		double score,
		String snippet,
		boolean cited
) {

	public static ChatCitationResponse from(RetrievedChunkResponse chunk, boolean cited) {
		return new ChatCitationResponse(
				chunk.rank(),
				chunk.chunkId(),
				chunk.pointId(),
				chunk.documentId(),
				chunk.filename(),
				chunk.pageNumber(),
				chunk.chunkIndex(),
				chunk.score(),
				snippet(chunk.content()),
				cited);
	}

	public static ChatCitationResponse from(MessageCitation citation) {
		Long chunkId = citation.getChunk() == null ? null : citation.getChunk().getId();
		Long documentId = citation.getDocument() == null ? null : citation.getDocument().getId();
		return new ChatCitationResponse(
				citation.getSourceRank(),
				chunkId,
				citation.getQdrantPointId(),
				documentId,
				citation.getDocumentName(),
				citation.getPageNumber(),
				citation.getChunkIndex(),
				citation.getScore().doubleValue(),
				citation.getSnippet(),
				citation.isCited());
	}

	private static String snippet(String content) {
		if (content == null) {
			return "";
		}
		String normalized = content.strip().replaceAll("\\s+", " ");
		int limit = 240;
		if (normalized.length() <= limit) {
			return normalized;
		}
		return normalized.substring(0, limit - 3) + "...";
	}
}
