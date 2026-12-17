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
     * 문제 하나. hasHint: 글 힌트가 있는 문제인지(없으면 화면이 "힌트 보기" 버튼을 숨긴다).
     * hint·removedOptions: 이번 풀이에서 이미 요청한 도움이면 다시 채워 준다(새로고침해도 받은 힌트가 그대로 보이게). 아니면 null
     */
    public record QuestionView(Long id, int orderNo, String question, List<String> options,
                               boolean hasHint, String hint, List<Integer> removedOptions) {
    }

    /** 글 힌트 */
    public record HintResponse(Long questionId, String hint) {
    }

    /** 50:50: 지울 오답 보기 번호 2개 (0~3, 작은 순) */
    public record FiftyFiftyResponse(Long questionId, List<Integer> removedOptions) {
    }

    /** 제출 결과: 점수 + 문제별 정답·내 답·해설·근거 페이지 */
    public record AttemptResult(Long attemptId, Long quizId, Long documentId, int score, int total,
                                List<QuestionResult> results) {
    }

    public record QuestionResult(Long questionId, int orderNo, String question, List<String> options,
                                 Integer selectedIndex, int answerIndex, boolean correct,
                                 String explanation, int sourcePage,
                                 boolean hintUsed, boolean fiftyFiftyUsed) {
    }
}
