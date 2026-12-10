package com.studyai.backend.document;

import com.studyai.backend.auth.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 그룹의 문서 목록·업로드. 그룹 멤버만 (아니면 403) */
@RestController
@RequestMapping("/api/groups/{groupId}/documents")
@RequiredArgsConstructor
public class GroupDocumentController {

    private final DocumentService documentService;

    /** 그룹 문서 목록 (최신순) */
    @GetMapping
    public List<DocumentResponse> list(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId) {
        return documentService.findByGroup(groupId, user.id());
    }

    /** 그룹에 PDF 업로드 (multipart/form-data, 필드 이름 "file"). 글자 추출까지 끝낸 뒤 응답, 임베딩은 백그라운드 */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId,
                                   @RequestPart("file") MultipartFile file) {
        return documentService.upload(groupId, user.id(), file);
    }
}
