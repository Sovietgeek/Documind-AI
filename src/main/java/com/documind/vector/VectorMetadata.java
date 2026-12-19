package com.documind.vector;

import com.documind.entity.Document;
import com.documind.entity.DocumentChunk;
import com.documind.entity.DocumentChunkEmbedding;

/**
 * Qdrant payload metadata for one chunk vector.
 *
 * <p>The point ID is stored in MySQL as {@code document_chunks.qdrant_point_id},
 * so retries overwrite the same point instead of creating duplicates.</p>
 */
public record VectorMetadata(
		String pointId,
		Long userId,
		Long documentId,
		Long chunkId,
		int chunkIndex,
		int pageNumber,
		String filename,
		String content,
		String contentHash,
		int tokenCount,
		String embeddingProvider,
		String embeddingModel,
		int embeddingDimensions,
		String embeddingSpace
) {

	public static VectorMetadata from(DocumentChunk chunk) {
		DocumentChunkEmbedding embedding = chunk.getEmbedding();
		if (embedding == null) {
			throw new IllegalStateException("Chunk " + chunk.getId() + " has no embedding.");
		}
		Document document = chunk.getDocument();
		return new VectorMetadata(
				chunk.getQdrantPointId(),
				document.getOwner().getId(),
				document.getId(),
				chunk.getId(),
				chunk.getChunkIndex(),
				chunk.getPageNumber(),
				document.getOriginalFilename(),
				chunk.getContent(),
				chunk.getContentHash(),
				chunk.getTokenCount(),
				embedding.getProvider(),
				embedding.getModel(),
				embedding.getDimensions(),
				embedding.getProvider() + ":" + embedding.getModel() + ":" + embedding.getDimensions());
	}

	/**
	 * Spring AI Qdrant stores the Document text in its {@code doc_content} payload field.
	 * The remaining fields are filter/citation metadata.
	 */
	public org.springframework.ai.document.Document toAiDocument() {
		java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
		// Spring AI's Qdrant value converter writes Long values as strings. Store the
		// IDs explicitly as strings and use keyword filters/indexes so the payload type
		// and the filter type can never drift apart.
		payload.put("userId", userId.toString());
		payload.put("documentId", documentId.toString());
		payload.put("chunkId", chunkId.toString());
		payload.put("chunkIndex", chunkIndex);
		payload.put("pageNumber", pageNumber);
		payload.put("filename", filename);
		payload.put("contentHash", contentHash);
		payload.put("tokenCount", tokenCount);
		payload.put("embeddingProvider", embeddingProvider);
		payload.put("embeddingModel", embeddingModel);
		payload.put("embeddingDimensions", embeddingDimensions);
		payload.put("embeddingSpace", embeddingSpace);
		return new org.springframework.ai.document.Document(pointId, content, payload);
	}
}
