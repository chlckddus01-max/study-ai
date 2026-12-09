package com.studyai.backend.document;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// 인터페이스만 선언하면 Spring Data JPA가 구현체(save, findById, findAll …)를 자동으로 만든다.
public interface DocumentRepository extends JpaRepository<Document, Long> {

    // 메서드 이름을 해석해서 SQL을 만든다: ... ORDER BY uploaded_at DESC, id DESC
    List<Document> findAllByOrderByUploadedAtDescIdDesc();

    List<Document> findByStatus(DocumentStatus status);

    /** 다른 스레드가 바꾼 상태를 덮어쓰지 않도록 progress만 갱신한다 */
    @Modifying
    @Transactional
    @Query("UPDATE Document d SET d.progress = :progress WHERE d.id = :id AND d.status = com.studyai.backend.document.DocumentStatus.PROCESSING")
    int updateProgress(@Param("id") Long id, @Param("progress") int progress);
}
