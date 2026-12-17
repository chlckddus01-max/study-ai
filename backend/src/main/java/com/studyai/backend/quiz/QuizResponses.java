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

    /**
     * 문제 하나. hasHint: 1단계 글 힌트가 있는 문제인지(없으면 화면은 바로 2단계 근거 페이지 힌트로).
     * hint·hintPage: 이번 풀이에서 이미 받은 힌트면 다시 채워 준다(새로고침해도 받은 힌트가 그대로 보이게). 아니면 null.
     * (근거 페이지를 결과의 sourcePage와 다른 이름으로 둔다: 제출 전 응답에는 sourcePage가 없다는 원칙을 테스트로 지키려고)
     */
    public record QuestionView(Long id, int orderNo, String question, List<String> options,
                               boolean hasHint, String hint, Integer hintPage) {
    }

    /** 1단계: 글 힌트 */
    public record HintResponse(Long questionId, String hint) {
    }

    /** 2단계: 근거 페이지 번호 (1부터) */
    public record SourceHintResponse(Long questionId, int sourcePage) {
    }

    /** 제출 결과: 점수 + 문제별 정답·내 답·해설·근거 페이지 */
    public record AttemptResult(Long attemptId, Long quizId, Long documentId, int score, int total,
                                List<QuestionResult> results) {
    }

    public record QuestionResult(Long questionId, int orderNo, String question, List<String> options,
                                 Integer selectedIndex, int answerIndex, boolean correct,
                                 String explanation, int sourcePage,
                                 int hintLevel) { // 받은 힌트 단계 0~2
    }
}
