package com.studyai.backend.document;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    /** PDF 업로드 (multipart/form-data, 필드 이름 "file"). 추출까지 끝난 뒤 DONE/FAILED 상태로 응답 */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@RequestPart("file") MultipartFile file) {
        return documentService.upload(file);
    }

    /** 문서 목록 (최신순). 지금은 그룹 구분 없이 전체 (모든 문서가 groupId=1) */
    @GetMapping
    public List<DocumentResponse> list() {
        return documentService.findAll();
    }

    /** 문서 상세 + 페이지별 텍스트 */
    @GetMapping("/{id}")
    public DocumentDetailResponse detail(@PathVariable Long id) {
        return documentService.findById(id);
    }

    /**
     * 원본 PDF 파일. 프론트 PDF 뷰어(react-pdf)가 이 주소로 파일을 읽는다.
     * inline: 다운로드 창 대신 브라우저에서 바로 열기. 파일명은 한글이 깨지지 않게 UTF-8로 인코딩
     */
    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> file(@PathVariable Long id) {
        DocumentService.StoredFile file = documentService.findFile(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(file.path()));
    }
}
