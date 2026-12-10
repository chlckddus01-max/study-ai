package com.studyai.backend.quiz;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 문서 하나로 만든 객관식 퀴즈 → quizzes. 문제는 quiz_questions에 따로 */
@Entity
@Table(name = "quizzes", indexes = @Index(name = "idx_quizzes_document", columnList = "document_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;          // 만든 사람 (users.id)

    @Column(nullable = false)
    private int questionCount;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public Quiz(Long documentId, Long createdBy, int questionCount) {
        this.documentId = documentId;
        this.createdBy = createdBy;
        this.questionCount = questionCount;
        this.createdAt = LocalDateTime.now();
    }
}
