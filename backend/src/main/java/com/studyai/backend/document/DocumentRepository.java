package com.studyai.backend.document;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

// 인터페이스만 선언하면 Spring Data JPA가 구현체(save, findById, findAll …)를 자동으로 만든다.
public interface DocumentRepository extends JpaRepository<Document, Long> {

    // 메서드 이름을 해석해서 SQL을 만든다: ... ORDER BY uploaded_at DESC, id DESC
    List<Document> findAllByOrderByUploadedAtDescIdDesc();
}
