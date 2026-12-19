package com.documind.repository;

import com.documind.entity.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MessageRepository extends JpaRepository<Message, Long> {

	Page<Message> findAllByConversationId(Long conversationId, Pageable pageable);

	long countByConversationId(Long conversationId);
}
