package com.studyai.backend.rag;

import com.studyai.backend.document.DocumentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DocumentEmbeddingController {

    private final DocumentEmbeddingService embeddingService;

    /** "다시 시도" 버튼. 작업을 큐에 넣고 PROCESSING 상태로 바로 응답한다 */
    @PostMapping("/api/documents/{id}/embeddings")
    public DocumentResponse reindex(@PathVariable long id) {
        return embeddingService.reindex(id);
    }

    /** RAG 도입 전에 올라온 문서 일괄 임베딩. TODO: 인증 기능이 생기면 관리자만 호출 가능하게 */
    @PostMapping("/api/admin/embeddings/backfill")
    public DocumentEmbeddingService.BackfillResult backfill() {
        return embeddingService.backfill();
    }
}
