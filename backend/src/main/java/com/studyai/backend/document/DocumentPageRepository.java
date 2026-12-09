package com.studyai.backend.document;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentPageRepository extends JpaRepository<DocumentPage, Long> {

    // WHERE document_id = ? ORDER BY page_number
    List<DocumentPage> findByDocumentIdOrderByPageNumber(Long documentId);

    long countByDocumentId(Long documentId);
}
