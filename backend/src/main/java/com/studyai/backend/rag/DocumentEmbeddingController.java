package com.studyai.backend.rag;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.document.DocumentAccess;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import com.studyai.backend.document.DocumentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DocumentEmbeddingController {

    private final DocumentEmbeddingService embeddingService;
    private final DocumentAccess documentAccess;

    /** "다시 시도" 버튼. 작업을 큐에 넣고 PROCESSING 상태로 바로 응답한다 */
    @PostMapping("/api/documents/{id}/embeddings")
    public DocumentResponse reindex(@AuthenticationPrincipal AuthUser user, @PathVariable long id) {
        documentAccess.requireMember(id, user.id()); // 문서가 속한 그룹의 멤버만 (아니면 403)
        return embeddingService.reindex(id);
    }

    /** RAG 도입 전에 올라온 문서 일괄 임베딩. 관리자만 (SecurityConfig: /api/admin/** → ROLE_ADMIN) */
    @PostMapping("/api/admin/embeddings/backfill")
    public DocumentEmbeddingService.BackfillResult backfill() {
        return embeddingService.backfill();
    }
}
