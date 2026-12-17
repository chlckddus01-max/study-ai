package com.studyai.backend.quiz;

import com.studyai.backend.quiz.QuizAi.DraftQuestion;
import com.studyai.backend.quiz.QuizAi.QuizDraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * AI 응답을 그대로 믿지 않고 검사한다. 문제가 없으면 빈 목록, 있으면 "무엇이 틀렸는지" 문장 목록.
 * 이 문장들은 다시 요청할 때 AI에게 그대로 알려 준다.
 */
final class QuizDraftValidator {

    static final int OPTION_COUNT = 4;

    private QuizDraftValidator() {
    }

    static List<String> problems(QuizDraft draft, int count, int pageCount) {
        List<String> problems = new ArrayList<>();
        if (draft == null || draft.questions() == null) {
            problems.add("questions 배열이 없다");
            return problems;
        }
        if (draft.questions().size() < count) {
            problems.add("문제가 " + count + "개여야 하는데 " + draft.questions().size() + "개다");
        }
        // 많이 왔으면 앞에서부터 count개만 쓴다 → 그 범위만 검사
        List<DraftQuestion> used = draft.questions().subList(0, Math.min(count, draft.questions().size()));
        for (int i = 0; i < used.size(); i++) {
            DraftQuestion q = used.get(i);
            String no = (i + 1) + "번 문제: ";
            if (q == null) {
                problems.add(no + "비어 있다");
                continue;
            }
            if (isBlank(q.question())) problems.add(no + "question이 비어 있다");
            if (q.options() == null || q.options().size() != OPTION_COUNT) {
                problems.add(no + "보기가 정확히 4개여야 한다");
            } else if (q.options().stream().anyMatch(QuizDraftValidator::isBlank)) {
                problems.add(no + "빈 보기가 있다");
            } else if (new HashSet<>(q.options().stream().map(String::strip).toList()).size() != OPTION_COUNT) {
                problems.add(no + "같은 보기가 두 번 나온다");
            }
            if (q.answerIndex() == null || q.answerIndex() < 0 || q.answerIndex() >= OPTION_COUNT) {
                problems.add(no + "answerIndex는 0~3이어야 한다");
            }
            if (isBlank(q.explanation())) problems.add(no + "explanation이 비어 있다");
            if (isBlank(q.hint())) {
                problems.add(no + "hint가 비어 있다");
            } else if (hintRevealsAnswer(q)) {
                problems.add(no + "hint에 정답 보기 문장이 그대로 들어 있다. 정답을 말하지 말고 생각할 방향만 알려 줘라");
            }
            if (q.sourcePage() == null || q.sourcePage() < 1 || q.sourcePage() > pageCount) {
                problems.add(no + "sourcePage는 1~" + pageCount + " 사이여야 한다");
            }
        }
        return problems;
    }

    /**
     * 힌트가 정답 보기를 그대로 담고 있는지. 띄어쓰기·마침표·대소문자 차이는 무시하고 비교한다
     * ("기본키는 NULL일 수 없다." 와 "기본키는 null일 수 없다"는 같은 문장).
     * 정답 보기가 한 글자("3", "예")면 다른 낱말 속에도 흔히 들어 있어 검사하지 않는다.
     */
    static boolean hintRevealsAnswer(DraftQuestion q) {
        if (q.options() == null || q.answerIndex() == null
                || q.answerIndex() < 0 || q.answerIndex() >= q.options().size()) {
            return false; // 보기·정답 번호 오류는 위에서 따로 잡는다
        }
        String answer = normalize(q.options().get(q.answerIndex()));
        return answer.length() >= 2 && normalize(q.hint()).contains(answer);
    }

    private static String normalize(String s) {
        return s == null ? "" : s.replaceAll("[\\s.。]", "").toLowerCase();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
