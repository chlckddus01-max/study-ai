package com.studyai.backend.quiz;

import java.time.LocalDateTime;
import java.util.List;

/** 퀴즈 API 응답 모양 모음 */
public final class QuizResponses {

    private QuizResponses() {
    }

    /** 목록 한 줄. myBestScore는 내가 푼 적이 없으면 null */
    public record QuizSummary(
            Long id,
            Long documentId,
            String documentName,
            int questionCount,
            LocalDateTime createdAt,
            String createdByNickname,
            Integer myBestScore,
            long myAttemptCount
    ) {
    }

    /** 푸는 화면용. 정답(answerIndex)·해설·근거 페이지는 일부러 넣지 않는다 (제출 후 결과에서만) */
    public record QuizView(Long id, Long documentId, String documentName, int questionCount,
                           List<QuestionView> questions) {
    }

    public record QuestionView(Long id, int orderNo, String question, List<String> options) {
    }

    /** 제출 결과: 점수 + 문제별 정답·내 답·해설·근거 페이지 */
    public record AttemptResult(Long attemptId, Long quizId, Long documentId, int score, int total,
                                List<QuestionResult> results) {
    }

    public record QuestionResult(Long questionId, int orderNo, String question, List<String> options,
                                 Integer selectedIndex, int answerIndex, boolean correct,
                                 String explanation, int sourcePage) {
    }
}
