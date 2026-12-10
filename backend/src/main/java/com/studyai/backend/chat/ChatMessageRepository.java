package com.studyai.backend.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    // 이 문서에서 내 대화, 최신순. Pageable로 개수를 제한한다 (PageRequest.of(0, 50) → LIMIT 50)
    List<ChatMessage> findByDocumentIdAndUserIdOrderByIdDesc(Long documentId, Long userId, Pageable pageable);
}
