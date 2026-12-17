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

/**
 * 힌트를 요청한 기록 → quiz_hint_requests. 한 줄 = "누가 어느 문제에서 몇 단계 힌트를 받았는지".
 *
 * 힌트는 제출 전에 받는데, 답(quiz_answers)은 제출할 때 생긴다. 그 사이에 서버가 기억해 두는 곳이다.
 * 제출하면 아직 제출에 묶이지 않은(attemptId null) 기록을 그 제출에 묶고, 가장 높은 단계를 quiz_answers.hint_level에 넣는다.
 * (화면이 보내 주는 "힌트 썼음" 값을 믿지 않는다 — 채점과 같은 원칙)
 *
 * 단계는 enum 문자열이 아니라 숫자로 둔다. Hibernate가 enum 칸에는 "이 값들만 허용" 제약(CHECK)을 만드는데,
 * ddl-auto는 그 제약을 나중에 고치지 않아 값을 추가할 수 없게 된다 (50:50 → 근거 페이지로 바꿀 때 실제로 겪음)
 */
@Entity
@Table(name = "quiz_hint_requests",
        indexes = @Index(name = "idx_quiz_hint_requests_user_question", columnList = "user_id, question_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizHintRequest {

    static final int TEXT = 1;    // 1단계: 글 힌트
    static final int SOURCE = 2;  // 2단계: 근거 페이지

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(nullable = false)
    private int level;

    /** 이 힌트를 받고 제출한 기록. 아직 제출 전이면 null */
    @Column(name = "attempt_id")
    private Long attemptId;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public QuizHintRequest(Long userId, Long questionId, int level) {
        this.userId = userId;
        this.questionId = questionId;
        this.level = level;
        this.createdAt = LocalDateTime.now();
    }

    /** 제출할 때 그 제출에 묶는다 */
    void attachTo(Long attemptId) {
        this.attemptId = attemptId;
    }
}
