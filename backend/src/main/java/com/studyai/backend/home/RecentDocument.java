package com.studyai.backend.home;

import com.studyai.backend.document.DocumentStatus;

import java.time.LocalDateTime;

/** 메인 화면 "최근 문서" 한 줄: 내 그룹들에 올라온 문서 + 그룹 이름 */
public record RecentDocument(
        Long id,
        String fileName,
        Long groupId,
        String groupName,
        LocalDateTime uploadedAt,
        DocumentStatus status
) {
}
