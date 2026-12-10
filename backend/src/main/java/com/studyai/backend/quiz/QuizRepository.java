package com.studyai.backend.quiz;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    // 문서 이름·만든 사람 닉네임을 JOIN으로 한 번에 (퀴즈마다 따로 조회하지 않게). 최신순
    @Query("""
            SELECT new com.studyai.backend.quiz.QuizRow(q.id, q.documentId, d.fileName, q.questionCount, q.createdAt, u.nickname)
            FROM Quiz q
                JOIN Document d ON d.id = q.documentId
                LEFT JOIN User u ON u.id = q.createdBy
            WHERE q.documentId = :documentId
            ORDER BY q.id DESC
            """)
    List<QuizRow> findRowsByDocument(@Param("documentId") Long documentId);

    @Query("""
            SELECT new com.studyai.backend.quiz.QuizRow(q.id, q.documentId, d.fileName, q.questionCount, q.createdAt, u.nickname)
            FROM Quiz q
                JOIN Document d ON d.id = q.documentId
                LEFT JOIN User u ON u.id = q.createdBy
            WHERE d.groupId = :groupId
            ORDER BY q.id DESC
            """)
    List<QuizRow> findRowsByGroup(@Param("groupId") Long groupId);
}
