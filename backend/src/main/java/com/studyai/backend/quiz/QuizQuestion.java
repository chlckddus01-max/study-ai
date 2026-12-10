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
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

/** 퀴즈 문제 하나 → quiz_questions. 정답(answerIndex)과 해설은 제출 전 응답에 절대 넣지 않는다 */
@Entity
@Table(name = "quiz_questions",
        uniqueConstraints = @UniqueConstraint(name = "uk_quiz_questions_quiz_order", columnNames = {"quiz_id", "order_no"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @Column(name = "order_no", nullable = false)
    private int orderNo;             // 1부터

    @Column(nullable = false, columnDefinition = "text")
    private String question;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> options;    // 보기 4개

    @Column(nullable = false)
    private int answerIndex;         // 정답 보기 번호 0~3

    @Column(nullable = false, columnDefinition = "text")
    private String explanation;

    @Column(nullable = false)
    private int sourcePage;          // 근거 페이지 (1부터)

    public QuizQuestion(Quiz quiz, int orderNo, String question, List<String> options,
                        int answerIndex, String explanation, int sourcePage) {
        this.quiz = quiz;
        this.orderNo = orderNo;
        this.question = question;
        this.options = options;
        this.answerIndex = answerIndex;
        this.explanation = explanation;
        this.sourcePage = sourcePage;
    }
}
