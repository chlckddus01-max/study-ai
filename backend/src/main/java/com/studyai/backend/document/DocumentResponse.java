package com.studyai.backend.document;

import java.time.LocalDateTime;

/** 목록·업로드 응답. 엔티티를 그대로 내보내지 않고 화면에 필요한 값만 담는다. */
public record DocumentResponse(
        Long id,
        String fileName,
        DocumentStatus status,
        Integer pageCount,
        LocalDateTime uploadedAt,
        Long userId,
        Long groupId,
        String errorMessage,
        Integer progress
) {
    public static DocumentResponse from(Document doc) {
        return new DocumentResponse(doc.getId(), doc.getFileName(), doc.getStatus(), doc.getPageCount(),
                doc.getUploadedAt(), doc.getUserId(), doc.getGroupId(), doc.getErrorMessage(),
                doc.getProgress());
    }
}
