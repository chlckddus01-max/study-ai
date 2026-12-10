package com.studyai.backend.quiz;

import com.studyai.backend.quiz.QuizResponses.QuestionResult;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 채점 규칙 단위 테스트 (DB 없이) */
class QuizGradingTest {

    // 문제 3개: id 11, 12, 13 / 정답 0, 1, 2번 보기
    static final List<QuizQuestion> QUESTIONS = List.of(question(11, 1, 0), question(12, 2, 1), question(13, 3, 2));

    static QuizQuestion question(long id, int orderNo, int answerIndex) {
        QuizQuestion q = new QuizQuestion(null, orderNo, "문제 " + orderNo, List.of("가", "나", "다", "라"),
                answerIndex, "해설", 1);
        ReflectionTestUtils.setField(q, "id", id);
        return q;
    }

    static long score(List<QuestionResult> results) {
        return results.stream().filter(QuestionResult::correct).count();
    }

    @Test
    void allCorrect() {
        List<QuestionResult> results = QuizService.grade(QUESTIONS, Map.of(11L, 0, 12L, 1, 13L, 2));
        assertThat(score(results)).isEqualTo(3);
    }

    @Test
    void wrongChoiceIsWrong() {
        List<QuestionResult> results = QuizService.grade(QUESTIONS, Map.of(11L, 0, 12L, 0, 13L, 2));
        assertThat(results).extracting(QuestionResult::correct).containsExactly(true, false, true);
        assertThat(results.get(1).selectedIndex()).isZero();
        assertThat(results.get(1).answerIndex()).isEqualTo(1);
    }

    @Test
    void unansweredOrMissingQuestionsAreWrong() {
        Map<Long, Integer> selected = new HashMap<>();
        selected.put(11L, null);   // 안 고름
        selected.put(12L, 1);      // 13번은 요청에 없음
        List<QuestionResult> results = QuizService.grade(QUESTIONS, selected);
        assertThat(results).extracting(QuestionResult::correct).containsExactly(false, true, false);
        assertThat(results.get(0).selectedIndex()).isNull();
        assertThat(results.get(2).selectedIndex()).isNull();
    }

    @Test
    void emptySubmissionScoresZeroButKeepsQuestionOrder() {
        List<QuestionResult> results = QuizService.grade(QUESTIONS, Map.of());
        assertThat(score(results)).isZero();
        assertThat(results).extracting(QuestionResult::orderNo).containsExactly(1, 2, 3);
    }
}
