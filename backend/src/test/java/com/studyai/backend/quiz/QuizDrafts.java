package com.studyai.backend.quiz;

import com.studyai.backend.quiz.QuizAi.DraftQuestion;
import com.studyai.backend.quiz.QuizAi.QuizDraft;

import java.util.ArrayList;
import java.util.List;

/** 테스트용 AI 응답. 문제 i의 정답은 i % 4번 보기, 근거 페이지는 1쪽 */
final class QuizDrafts {

    private QuizDrafts() {
    }

    static QuizDraft valid(int count) {
        List<DraftQuestion> questions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            questions.add(question(i, List.of("A" + i, "B" + i, "C" + i, "D" + i), i % 4, 1));
        }
        return new QuizDraft(questions);
    }

    static DraftQuestion question(int i, List<String> options, Integer answerIndex, Integer sourcePage) {
        return new DraftQuestion("문제 " + (i + 1), options, answerIndex, "해설 " + (i + 1), sourcePage,
                "힌트 " + (i + 1));
    }

    static DraftQuestion withHint(List<String> options, int answerIndex, String hint) {
        return new DraftQuestion("문제", options, answerIndex, "해설", 1, hint);
    }
}
