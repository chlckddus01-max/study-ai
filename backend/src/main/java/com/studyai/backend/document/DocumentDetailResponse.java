package com.studyai.backend.document;

import java.time.LocalDateTime;
import java.util.List;

/** 상세 응답: 문서 정보 + 페이지별 추출 텍스트 */
public record DocumentDetailResponse(
        Long id,
        String fileName,
        DocumentStatus status,
        Integer pageCount,
        LocalDateTime uploadedAt,
        Long userId,
        Long groupId,
        String errorMessage,
        List<PageResponse> pages
) {
    public record PageResponse(int pageNumber, String text) {
    }

    public static DocumentDetailResponse from(Document doc, List<DocumentPage> pages) {
        return new DocumentDetailResponse(doc.getId(), doc.getFileName(), doc.getStatus(), doc.getPageCount(),
                doc.getUploadedAt(), doc.getUserId(), doc.getGroupId(), doc.getErrorMessage(),
                pages.stream().map(p -> new PageResponse(p.getPageNumber(), p.getContent())).toList());
    }
}
