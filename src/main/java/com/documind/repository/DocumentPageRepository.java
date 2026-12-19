package com.documind.repository;

import com.documind.entity.DocumentPage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentPageRepository extends JpaRepository<DocumentPage, Long> {

	Page<DocumentPage> findAllByDocumentId(Long documentId, Pageable pageable);
}
