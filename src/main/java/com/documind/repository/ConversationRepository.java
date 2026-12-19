package com.documind.repository;

import com.documind.entity.Conversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, Long> {

	@EntityGraph(attributePaths = "document")
	Page<Conversation> findAllByOwnerId(Long ownerId, Pageable pageable);

	@EntityGraph(attributePaths = "document")
	Page<Conversation> findAllByOwnerIdAndDocumentId(Long ownerId, Long documentId,
			Pageable pageable);

	/**
	 * Loads the conversation and its document in one query. The document is nullable
	 * because a deleted document clears the link while leaving the history intact.
	 */
	@Query("select c from Conversation c left join fetch c.document "
			+ "where c.id = :id and c.owner.id = :ownerId")
	Optional<Conversation> findOwnedWithDocument(@Param("id") Long id,
			@Param("ownerId") Long ownerId);
}
