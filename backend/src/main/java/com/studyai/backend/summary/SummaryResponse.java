package com.studyai.backend.summary;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 요약 응답.
 * cached: true면 저장돼 있던 요약을 돌려준 것 (이번 요청에서 AI를 부르지 않음)
 */
public record SummaryResponse(
        Long documentId,
        List<String> summary,
        List<KeyConcept> concepts,
        int chunkCount,
        LocalDateTime createdAt,
        boolean cached
) {
    public static SummaryResponse from(DocumentSummary s, boolean cached) {
        return new SummaryResponse(s.getDocument().getId(), s.getSummaryLines(), s.getConcepts(),
                s.getChunkCount(), s.getCreatedAt(), cached);
    }
}
