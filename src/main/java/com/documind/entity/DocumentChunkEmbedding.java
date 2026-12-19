package com.documind.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * The embedding generated for one chunk.
 *
 * <p>Vectors are stored as compact big-endian float32 bytes so they can be sent
 * to Qdrant in Phase 4 without calling the embedding provider again. Provider,
 * model, and dimension are stored beside the vector to prevent accidental mixing
 * of vector spaces.</p>
 */
@Entity
@Table(name = "document_chunk_embeddings", uniqueConstraints = {
		@UniqueConstraint(name = "uk_chunk_embeddings_chunk", columnNames = "chunk_id")
})
public class DocumentChunkEmbedding extends BaseEntity {

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "chunk_id", nullable = false, unique = true)
	private DocumentChunk chunk;

	@Column(nullable = false, length = 50)
	private String provider;

	@Column(nullable = false, length = 100)
	private String model;

	@Column(nullable = false)
	private int dimensions;

	@Lob
	@Column(nullable = false, columnDefinition = "MEDIUMBLOB")
	private byte[] vector;

	@Column(name = "vector_hash", nullable = false, length = 64)
	private String vectorHash;

	protected DocumentChunkEmbedding() {
	}

	public DocumentChunkEmbedding(String provider, String model, int dimensions,
			byte[] vector, String vectorHash) {
		if (vector == null || vector.length == 0) {
			throw new IllegalArgumentException("Embedding vector cannot be empty.");
		}
		if (dimensions < 1 || vector.length != dimensions * Float.BYTES) {
			throw new IllegalArgumentException("Embedding vector length does not match its dimensions.");
		}
		this.provider = provider;
		this.model = model;
		this.dimensions = dimensions;
		this.vector = vector;
		this.vectorHash = vectorHash;
	}

	void setChunk(DocumentChunk chunk) {
		this.chunk = chunk;
	}

	public DocumentChunk getChunk() {
		return chunk;
	}

	public String getProvider() {
		return provider;
	}

	public String getModel() {
		return model;
	}

	public int getDimensions() {
		return dimensions;
	}

	public byte[] getVector() {
		return vector;
	}

	public String getVectorHash() {
		return vectorHash;
	}
}
