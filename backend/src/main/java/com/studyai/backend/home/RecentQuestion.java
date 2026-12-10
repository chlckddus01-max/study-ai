package com.studyai.backend.home;

import java.time.LocalDateTime;

/** 메인 화면 "최근 질문" 한 줄이자 "이어서 공부하기"(가장 최근 질문 하나): 내가 한 질문 + 문서·그룹 이름 */
public record RecentQuestion(
        Long documentId,
        String documentName,
        String groupName,
        String question,
        LocalDateTime askedAt
) {
}
