package com.studyai.backend.notification;

/** 알림 종류. DB에는 이름(문자열)으로 저장한다 */
public enum NotificationType {
    DOCUMENT_UPLOADED,   // 그룹에 새 문서 → 그룹 멤버들
    EMBEDDING_DONE,      // 내 문서 질문 준비 완료 → 올린 사람
    EMBEDDING_FAILED,    // 내 문서 처리 실패 → 올린 사람
    QUIZ_CREATED,        // 새 퀴즈 → 그룹 멤버들
    MEMBER_JOINED,       // 새 멤버 → 방장
    OWNER_ASSIGNED,      // 방장이 됨 → 당사자
    MEMBER_REMOVED       // 그룹에서 내보내짐 → 당사자
}
