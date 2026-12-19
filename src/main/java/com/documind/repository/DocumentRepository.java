package com.documind.repository;

import com.documind.entity.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DocumentRepository extends JpaRepository<Document, Long> {

	Page<Document> findAllByOwnerId(Long ownerId, Pageable pageable);

	Optional<Document> findByIdAndOwnerId(Long id, Long ownerId);

	boolean existsByIdAndOwnerId(Long id, Long ownerId);

	boolean existsByOwnerIdAndSha256(Long ownerId, String sha256);

	/**
	 * Loads everything the indexer needs in one read-only transaction: the owner,
	 * chunks, and each chunk's embedding. The returned entity is detached before the
	 * Qdrant call so no database transaction is held open during network I/O.
	 */
	@EntityGraph(attributePaths = { "owner", "chunks", "chunks.embedding" })
	@Query("select d from Document d where d.id = :id")
	Optional<Document> findIndexingSourceById(@Param("id") Long id);
}
