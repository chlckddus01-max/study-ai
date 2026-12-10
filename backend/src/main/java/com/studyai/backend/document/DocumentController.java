package com.studyai.backend.document;

import com.studyai.backend.auth.AuthUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    // 업로드·목록은 그룹 기준으로 옮겼다 → GroupDocumentController (/api/groups/{groupId}/documents)

    /** 문서 상세 + 페이지별 텍스트. 문서가 속한 그룹의 멤버만 (아니면 403) */
    @GetMapping("/{id}")
    public DocumentDetailResponse detail(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return documentService.findById(id, user.id());
    }

    /**
     * 원본 PDF 파일. 프론트 PDF 뷰어(react-pdf)가 이 주소로 파일을 읽는다.
     * inline: 다운로드 창 대신 브라우저에서 바로 열기. 파일명은 한글이 깨지지 않게 UTF-8로 인코딩
     */
    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> file(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        DocumentService.StoredFile file = documentService.findFile(id, user.id());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(file.content());
    }
}
