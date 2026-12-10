package com.studyai.backend.stats;

import java.time.LocalDateTime;
import java.util.List;

/** 오답 노트 한 줄: 틀린 문제와 내 답, 정답, 해설, 근거 페이지. 같은 문제를 여러 번 틀렸으면 가장 최근 것 하나 */
public record WrongAnswer(
        Long questionId,
        Long quizId,
        Long documentId,
        String documentName,
        Long groupId,
        String groupName,
        String question,
        List<String> options,
        Integer selectedIndex,   // 내 답. 답하지 않았으면 null
        int answerIndex,
        String explanation,
        int sourcePage,
        LocalDateTime answeredAt
) {
}
