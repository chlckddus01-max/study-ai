package com.studyai.backend.summary;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.document.DocumentAccess;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentSummaryController {

    private final DocumentSummaryService summaryService;
    private final DocumentAccess documentAccess;

    /**
     * 문서 요약. 처음에는 AI로 만들어 저장하고(문서 길이에 따라 수 초~1분), 이후에는 저장된 요약을 바로 돌려준다.
     * POST인 이유: 처음 호출은 요약을 "만드는" 작업(서버 상태 변경 + 비용 발생)이라서.
     */
    @PostMapping("/{id}/summary")
    public SummaryResponse summarize(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        documentAccess.requireMember(id, user.id()); // 문서가 속한 그룹의 멤버만 (아니면 403)
        return summaryService.summarize(id);
    }
}
