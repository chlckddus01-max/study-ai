package com.studyai.backend.document;

import com.studyai.backend.common.InvalidRequestException;
import com.studyai.backend.common.NotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * 업로드 → 파일 저장 → 페이지별 텍스트 추출 → 상태 변경.
 * 지금은 요청 안에서 동기로 처리한다. (나중에 Redis 작업 큐로 비동기 전환 예정)
 *
 * 메서드 전체를 하나의 트랜잭션으로 묶지 않은 이유: 추출이 실패해도 "FAILED" 상태는 DB에 남아야 하기 때문.
 * repository.save()가 각각 자기 트랜잭션으로 바로 저장한다.
 */
@Slf4j
@Service
public class DocumentService {

    static final long MAX_FILE_SIZE = 20L * 1024 * 1024; // 20MB
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(); // PDF 파일은 항상 이 5바이트로 시작

    private final DocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final PdfTextExtractor extractor;
    private final Path uploadDir;

    public DocumentService(DocumentRepository documentRepository,
                           DocumentPageRepository pageRepository,
                           PdfTextExtractor extractor,
                           @Value("${app.storage.upload-dir}") String uploadDir) {
        this.documentRepository = documentRepository;
        this.pageRepository = pageRepository;
        this.extractor = extractor;
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    public DocumentResponse upload(MultipartFile file) {
        validate(file);

        // ① PROCESSING 상태로 먼저 저장 → id가 생긴다
        Document doc = documentRepository.save(Document.uploaded(cleanFileName(file.getOriginalFilename())));

        // ② 파일 저장: uploads/{id}_{uuid}.pdf (원래 파일명은 겹치거나 이상한 문자가 있을 수 있어 쓰지 않음)
        Path stored;
        try {
            stored = store(file, doc.getId());
            doc.storedAt(stored.toString());
        } catch (IOException e) {
            log.error("파일 저장 실패 documentId={}", doc.getId(), e);
            doc.markFailed("파일을 저장하지 못했어요");
            return DocumentResponse.from(documentRepository.save(doc));
        }

        // ③ 페이지별 텍스트 추출 → document_pages에 저장 → DONE / FAILED
        try {
            PdfTextExtractor.Result result = extractor.extract(stored);
            if (result.pages().isEmpty()) {
                doc.markFailed("글자를 읽지 못했어요 (스캔 이미지일 수 있어요)");
            } else {
                Document owner = doc;
                List<DocumentPage> pages = result.pages().stream()
                        .map(p -> new DocumentPage(owner, p.pageNumber(), p.text()))
                        .toList();
                pageRepository.saveAll(pages); // 하나의 트랜잭션: 중간에 실패하면 모두 취소
                doc.markDone(result.pageCount());
            }
        } catch (Exception | LinkageError e) {
            // LinkageError(NoClassDefFoundError 등)는 Exception이 아니라서 따로 잡는다.
            // 놓치면 문서가 PROCESSING 상태로 영원히 남는다.
            log.warn("텍스트 추출 실패 documentId={}: {}", doc.getId(), e.toString());
            doc.markFailed("PDF를 읽지 못했어요. 파일이 손상되었을 수 있어요");
        }
        return DocumentResponse.from(documentRepository.save(doc));
    }

    public List<DocumentResponse> findAll() {
        return documentRepository.findAllByOrderByUploadedAtDescIdDesc().stream()
                .map(DocumentResponse::from)
                .toList();
    }

    public DocumentDetailResponse findById(Long id) {
        Document doc = documentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("문서를 찾을 수 없어요: " + id));
        return DocumentDetailResponse.from(doc, pageRepository.findByDocumentIdOrderByPageNumber(id));
    }

    /** 저장된 PDF 파일. 문서가 없거나 파일이 사라졌으면 404 */
    public StoredFile findFile(Long id) {
        Document doc = documentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("문서를 찾을 수 없어요: " + id));
        if (doc.getStoredPath() == null || !Files.isRegularFile(Path.of(doc.getStoredPath()))) {
            throw new NotFoundException("문서 파일을 찾을 수 없어요: " + id);
        }
        return new StoredFile(doc.getFileName(), Path.of(doc.getStoredPath()));
    }

    public record StoredFile(String fileName, Path path) {
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("파일이 비어 있어요");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new InvalidRequestException("20MB 이하 PDF만 올릴 수 있어요");
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase().endsWith(".pdf")) {
            throw new InvalidRequestException("PDF 파일만 올릴 수 있어요");
        }
        // 확장자만 .pdf로 바꾼 다른 파일을 막기 위해 실제 내용의 앞부분도 확인
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(PDF_MAGIC.length);
            if (!Arrays.equals(head, PDF_MAGIC)) {
                throw new InvalidRequestException("PDF 파일만 올릴 수 있어요");
            }
        } catch (IOException e) {
            throw new InvalidRequestException("파일을 읽지 못했어요");
        }
    }

    private Path store(MultipartFile file, Long documentId) throws IOException {
        Files.createDirectories(uploadDir);
        Path target = uploadDir.resolve(documentId + "_" + UUID.randomUUID() + ".pdf");
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target);
        }
        return target;
    }

    /**
     * 경로가 섞여 들어온 파일명("C:\\fakepath\\a.pdf" 등)에서 파일명만 남기고,
     * 한글을 NFC로 맞춘다. macOS는 파일명을 자모 분리형(NFD: ㄷ+ㅐ)으로 보내서, 그대로 저장하면
     * Windows 등에서 "ㄷㅐㅈㅜㅇ"처럼 깨져 보이고 검색에도 안 걸린다.
     */
    static String cleanFileName(String original) {
        String name = StringUtils.getFilename(StringUtils.cleanPath(original.replace('\\', '/')));
        if (name == null || name.isBlank()) {
            return "document.pdf";
        }
        return Normalizer.normalize(name, Normalizer.Form.NFC);
    }
}
