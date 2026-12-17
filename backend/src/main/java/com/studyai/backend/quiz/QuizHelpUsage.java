package com.studyai.backend.quiz;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 힌트·50:50을 요청한 기록 → quiz_help_usages.
 *
 * 힌트는 제출 전에 받는데, 답(quiz_answers)은 제출할 때 생긴다. 그 사이에 "누가 어느 문제에서 도움을 받았는지"를
 * 서버가 기억해 두는 곳이다. 제출하면 아직 제출에 묶이지 않은(attemptId null) 기록을 그 제출에 묶고,
 * quiz_answers.hint_used / fifty_fifty_used를 이 기록으로 채운다. (화면이 보내 주는 값을 믿지 않는다 — 채점과 같은 원칙)
 */
@Entity
@Table(name = "quiz_help_usages",
        indexes = @Index(name = "idx_quiz_help_usages_user_question", columnList = "user_id, question_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizHelpUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HelpKind kind;

    /** 이 도움을 받고 제출한 기록. 아직 제출 전이면 null */
    @Column(name = "attempt_id")
    private Long attemptId;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public QuizHelpUsage(Long userId, Long questionId, HelpKind kind) {
        this.userId = userId;
        this.questionId = questionId;
        this.kind = kind;
        this.createdAt = LocalDateTime.now();
    }

    /** 제출할 때 그 제출에 묶는다 */
    void attachTo(Long attemptId) {
        this.attemptId = attemptId;
    }
}
