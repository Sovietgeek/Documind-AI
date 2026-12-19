package com.documind.repository;

import com.documind.entity.MessageCitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface MessageCitationRepository extends JpaRepository<MessageCitation, Long> {

	@Query("select c from MessageCitation c where c.message.id in :messageIds "
			+ "order by c.sourceRank asc")
	List<MessageCitation> findAllForMessages(@Param("messageIds") Collection<Long> messageIds);

	List<MessageCitation> findAllByMessageIdOrderBySourceRankAsc(Long messageId);
}
