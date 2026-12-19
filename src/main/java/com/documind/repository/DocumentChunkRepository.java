package com.documind.repository;

import com.documind.entity.DocumentChunk;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, Long> {

	Page<DocumentChunk> findAllByDocumentId(Long documentId, Pageable pageable);

	/**
	 * Loads the authoritative page, chunk index, filename, owner, and content for a set
	 * of retrieved chunk IDs. Qdrant is only a candidate retriever; the chat layer uses
	 * these rows to build and persist citations.
	 */
	@EntityGraph(attributePaths = { "document", "document.owner" })
	@Query("select c from DocumentChunk c where c.id in :ids")
	List<DocumentChunk> findWithDocumentByIdIn(@Param("ids") Collection<Long> ids);
}
