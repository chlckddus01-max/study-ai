package com.studyai.backend.quiz;

import com.studyai.backend.ai.AiCost;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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

    @Embedded
    private AiCost cost;             // 만드는 데 든 AI 호출·토큰·시간 (기록 도입 전 퀴즈는 null)

    public Quiz(Long documentId, Long createdBy, int questionCount, AiCost cost) {
        this.documentId = documentId;
        this.createdBy = createdBy;
        this.questionCount = questionCount;
        this.cost = cost;
        this.createdAt = LocalDateTime.now();
    }
}
