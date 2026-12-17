package com.studyai.backend.document;

import com.studyai.backend.common.InvalidRequestException;
import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.group.GroupAccess;
import com.studyai.backend.group.StudyGroup;
import com.studyai.backend.group.StudyGroupRepository;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import com.studyai.backend.rag.EmbeddingJobQueue;
import com.studyai.backend.storage.StorageService;
import com.studyai.backend.notification.NotificationEvents.DocumentUploaded;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 업로드 → 파일 저장 → 페이지별 텍스트 추출 → 임베딩 큐에 등록. 임베딩은 백그라운드에서 하고, 끝나면 DONE.
 * 지금은 요청 안에서 동기로 처리한다. (나중에 Redis 작업 큐로 비동기 전환 예정)
 *
 * 메서드 전체를 하나의 트랜잭션으로 묶지 않은 이유: 추출이 실패해도 "FAILED" 상태는 DB에 남아야 하기 때문.
 * repository.save()가 각각 자기 트랜잭션으로 바로 저장한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    // 무료 배포(Neon 1GB, Render 메모리 512MB)에 맞춘 제한. application.yml의 multipart 제한과 같이 바꿀 것
    static final long MAX_FILE_SIZE = 10L * 1024 * 1024; // 10MB
    static final String TOO_LARGE_MESSAGE = "10MB 이하 PDF만 올릴 수 있어요";
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(); // PDF 파일은 항상 이 5바이트로 시작

    private final DocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final PdfTextExtractor extractor;
    private final StorageService storage; // 실제 저장 위치는 구현체가 결정 (지금은 DB)
    private final EmbeddingJobQueue embeddingJobs;
    private final DocumentAccess documentAccess;
    private final GroupAccess groupAccess;
    private final UserRepository userRepository;
    private final StudyGroupRepository groupRepository;
    private final ApplicationEventPublisher events;

    /** 그룹에 PDF 업로드. 그룹 멤버만 (아니면 403) */
    public DocumentResponse upload(Long groupId, Long userId, MultipartFile file) {
        groupAccess.requireMember(groupId, userId);
        byte[] content = readAndValidate(file);
        String nickname = userRepository.findById(userId).map(User::getNickname).orElse(null);

        // ① PROCESSING 상태로 먼저 저장 → id가 생긴다
        Document doc = documentRepository.save(
                Document.uploaded(cleanFileName(file.getOriginalFilename()), userId, groupId));

        // ② 원본 파일 저장
        try {
            storage.save(doc, content);
        } catch (RuntimeException e) {
            log.error("파일 저장 실패 documentId={}", doc.getId(), e);
            doc.markFailed("파일을 저장하지 못했어요");
            return DocumentResponse.from(documentRepository.save(doc), nickname);
        }

        // ③ 페이지별 텍스트 추출 → document_pages에 저장
        PdfTextExtractor.Result result;
        try {
            result = extractor.extract(content);
            if (result.pages().isEmpty()) {
                doc.markFailed("글자를 읽지 못했어요 (스캔 이미지일 수 있어요)");
                return DocumentResponse.from(documentRepository.save(doc), nickname);
            }
            Document owner = doc;
            List<DocumentPage> pages = result.pages().stream()
                    .map(p -> new DocumentPage(owner, p.pageNumber(), p.text()))
                    .toList();
            pageRepository.saveAll(pages); // 하나의 트랜잭션: 중간에 실패하면 모두 취소
            doc.markTextExtracted(result.pageCount());
        } catch (Exception | LinkageError e) {
            // LinkageError(NoClassDefFoundError 등)는 Exception이 아니라서 따로 잡는다.
            // 놓치면 문서가 PROCESSING 상태로 영원히 남는다.
            log.warn("텍스트 추출 실패 documentId={}: {}", doc.getId(), e.toString());
            doc.markFailed("PDF를 읽지 못했어요. 파일이 손상되었을 수 있어요");
            return DocumentResponse.from(documentRepository.save(doc), nickname);
        }

        // ④ 임베딩은 백그라운드에서. 실패해도 페이지 텍스트가 남아 있어 임베딩만 다시 할 수 있다
        Document saved = documentRepository.save(doc);
        // 그룹 멤버들에게 "새 문서" 알림. 저장이 끝난 뒤라 바로 실행되고, 실패해도 업로드는 성공으로 남는다
        events.publishEvent(new DocumentUploaded(saved.getId(), groupId, userId, saved.getFileName()));
        embeddingJobs.submit(saved.getId());
        return DocumentResponse.from(saved, nickname);
    }

    /** 그룹의 문서 목록 (최신순). 그룹 멤버만 */
    public List<DocumentResponse> findByGroup(Long groupId, Long userId) {
        groupAccess.requireMember(groupId, userId);
        List<Document> docs = documentRepository.findByGroupIdOrderByUploadedAtDescIdDesc(groupId);
        // 올린 사람 닉네임: 문서마다 사용자를 따로 조회하지 않고 id를 모아 한 번에 (WHERE id IN (...))
        Set<Long> userIds = docs.stream().map(Document::getUserId).collect(Collectors.toSet());
        Map<Long, String> nicknames = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname));
        return docs.stream()
                .map(doc -> DocumentResponse.from(doc, nicknames.get(doc.getUserId())))
                .toList();
    }

    /** 문서 상세. 문서가 속한 그룹의 멤버만 */
    public DocumentDetailResponse findById(Long id, Long userId) {
        Document doc = documentAccess.requireMember(id, userId);
        String groupName = groupRepository.findById(doc.getGroupId()).map(StudyGroup::getName).orElse(null);
        return DocumentDetailResponse.from(doc, groupName, pageRepository.findByDocumentIdOrderByPageNumber(id));
    }

    /** 저장된 원본 PDF. 문서나 파일이 없으면 404, 그룹 멤버가 아니면 403 */
    public StoredFile findFile(Long id, Long userId) {
        Document doc = documentAccess.requireMember(id, userId);
        byte[] content = storage.load(id)
                .orElseThrow(() -> new NotFoundException("문서 파일을 찾을 수 없어요: " + id));
        return new StoredFile(doc.getFileName(), content);
    }

    public record StoredFile(String fileName, byte[] content) {
    }

    /** 파일을 한 번만 읽어서(최대 10MB) 검증·저장·추출에 같이 쓴다 */
    private byte[] readAndValidate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("파일이 비어 있어요");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new InvalidRequestException(TOO_LARGE_MESSAGE);
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase().endsWith(".pdf")) {
            throw new InvalidRequestException("PDF 파일만 올릴 수 있어요");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new InvalidRequestException("파일을 읽지 못했어요");
        }
        // 확장자만 .pdf로 바꾼 다른 파일을 막기 위해 실제 내용의 앞부분도 확인
        if (content.length < PDF_MAGIC.length
                || !Arrays.equals(Arrays.copyOf(content, PDF_MAGIC.length), PDF_MAGIC)) {
            throw new InvalidRequestException("PDF 파일만 올릴 수 있어요");
        }
        return content;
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
