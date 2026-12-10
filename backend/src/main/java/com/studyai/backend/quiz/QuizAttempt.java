package com.studyai.backend.quiz;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 퀴즈를 한 번 풀어 제출한 기록 → quiz_attempts. 같은 퀴즈를 여러 번 풀 수 있다 */
@Entity
@Table(name = "quiz_attempts", indexes = @Index(name = "idx_quiz_attempts_user_quiz", columnList = "user_id, quiz_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private int score;               // 맞힌 개수

    @Column(nullable = false)
    private int total;               // 전체 문제 수

    @Column(nullable = false)
    private LocalDateTime submittedAt;

    public QuizAttempt(Quiz quiz, Long userId, int score, int total) {
        this.quiz = quiz;
        this.userId = userId;
        this.score = score;
        this.total = total;
        this.submittedAt = LocalDateTime.now();
    }
}
