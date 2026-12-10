package com.studyai.backend.quiz;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 제출 한 번 안의 문제별 내 답 → quiz_answers. Phase 4 오답 노트가 correct = false인 줄을 모아 쓴다 */
@Entity
@Table(name = "quiz_answers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id", nullable = false)
    private QuizAttempt attempt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private QuizQuestion question;

    private Integer selectedIndex;   // 고른 보기 0~3. 답을 고르지 않았으면 null

    @Column(nullable = false)
    private boolean correct;

    public QuizAnswer(QuizAttempt attempt, QuizQuestion question, Integer selectedIndex, boolean correct) {
        this.attempt = attempt;
        this.question = question;
        this.selectedIndex = selectedIndex;
        this.correct = correct;
    }
}
