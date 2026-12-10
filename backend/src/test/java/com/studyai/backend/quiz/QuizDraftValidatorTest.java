package com.studyai.backend.quiz;

import com.studyai.backend.quiz.QuizAi.QuizDraft;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuizDraftValidatorTest {

    @Test
    void validDraftHasNoProblems() {
        assertThat(QuizDraftValidator.problems(QuizDrafts.valid(5), 5, 3)).isEmpty();
    }

    @Test
    void extraQuestionsAreIgnoredButFewerIsAProblem() {
        assertThat(QuizDraftValidator.problems(QuizDrafts.valid(6), 5, 3)).isEmpty();
        assertThat(QuizDraftValidator.problems(QuizDrafts.valid(4), 5, 3))
                .containsExactly("문제가 5개여야 하는데 4개다");
    }

    @Test
    void reportsEachBrokenField() {
        QuizDraft draft = new QuizDraft(List.of(
                QuizDrafts.question(0, List.of("a", "b", "c"), 0, 1),          // 보기 3개
                QuizDrafts.question(1, List.of("a", "b", "c", "d"), 4, 1),     // 정답 번호 범위 밖
                QuizDrafts.question(2, List.of("a", "b", "c", "d"), 0, 9),     // 없는 페이지
                QuizDrafts.question(3, List.of("a", "a ", "c", "d"), null, 0)  // 같은 보기, 정답 없음, 0쪽
        ));
        assertThat(QuizDraftValidator.problems(draft, 4, 3)).containsExactly(
                "1번 문제: 보기가 정확히 4개여야 한다",
                "2번 문제: answerIndex는 0~3이어야 한다",
                "3번 문제: sourcePage는 1~3 사이여야 한다",
                "4번 문제: 같은 보기가 두 번 나온다",
                "4번 문제: answerIndex는 0~3이어야 한다",
                "4번 문제: sourcePage는 1~3 사이여야 한다");
    }

    @Test
    void missingQuestionsArray() {
        assertThat(QuizDraftValidator.problems(new QuizDraft(null), 5, 3)).containsExactly("questions 배열이 없다");
    }

    @Test
    void spreadPicksEvenly() {
        List<Integer> hundred = java.util.stream.IntStream.range(0, 100).boxed().toList();
        assertThat(QuizService.spread(hundred, 4)).containsExactly(0, 25, 50, 75);
        assertThat(QuizService.spread(List.of(1, 2), 4)).containsExactly(1, 2);
    }
}
