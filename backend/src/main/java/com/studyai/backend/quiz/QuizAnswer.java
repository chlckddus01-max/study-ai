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

    // 이 문제를 풀 때 글 힌트 / 50:50을 썼는지. 점수에는 영향이 없고 결과 화면·학습 현황에 표시만 한다.
    // 이미 있는 행에도 컬럼을 붙여야 해서 DB 기본값(false)을 둔다 (ddl-auto가 NOT NULL 컬럼을 추가할 때 기존 행을 false로 채움)
    @Column(nullable = false, columnDefinition = "boolean not null default false")
    private boolean hintUsed;

    @Column(nullable = false, columnDefinition = "boolean not null default false")
    private boolean fiftyFiftyUsed;

    public QuizAnswer(QuizAttempt attempt, QuizQuestion question, Integer selectedIndex, boolean correct) {
        this(attempt, question, selectedIndex, correct, false, false);
    }

    public QuizAnswer(QuizAttempt attempt, QuizQuestion question, Integer selectedIndex, boolean correct,
                      boolean hintUsed, boolean fiftyFiftyUsed) {
        this.hintUsed = hintUsed;
        this.fiftyFiftyUsed = fiftyFiftyUsed;
        this.attempt = attempt;
        this.question = question;
        this.selectedIndex = selectedIndex;
        this.correct = correct;
    }
}
