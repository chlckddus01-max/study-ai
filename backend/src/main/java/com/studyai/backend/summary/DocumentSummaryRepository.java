package com.studyai.backend.summary;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface DocumentSummaryRepository extends JpaRepository<DocumentSummary, Long> {

    Optional<DocumentSummary> findByDocumentId(Long documentId);

    /**
     * 재사용 횟수 +1. 읽고 → 더하고 → 저장하면 동시에 두 요청이 오면 하나가 사라지므로, DB에서 한 문장으로 더한다.
     * @Modifying: SELECT가 아니라 UPDATE 쿼리라는 표시
     */
    @Transactional
    @Modifying
    @Query("update DocumentSummary s set s.reuseCount = s.reuseCount + 1 where s.id = :id")
    int incrementReuseCount(Long id);
}
