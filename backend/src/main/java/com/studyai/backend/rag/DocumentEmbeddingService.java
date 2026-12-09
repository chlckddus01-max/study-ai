package com.studyai.backend.rag;

import com.studyai.backend.common.InvalidRequestException;
import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentPageRepository;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.document.DocumentResponse;
import com.studyai.backend.document.DocumentStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 이미 올라간 문서를 다시 임베딩한다. 페이지 텍스트가 DB에 있으므로 PDF는 다시 읽지 않는다.
 * reindex: 임베딩에 실패한 문서("다시 시도"), backfill: RAG 도입 전에 올라온 문서
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentEmbeddingService {

    private final DocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final DocumentChunkRepository chunkRepository;
    private final EmbeddingJobQueue jobs;

    public DocumentResponse reindex(long documentId) {
        Document doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new NotFoundException("문서를 찾을 수 없어요: " + documentId));
        if (doc.getStatus() == DocumentStatus.PROCESSING) {
            throw new InvalidRequestException("이미 처리 중인 문서예요");
        }
        if (pageRepository.countByDocumentId(documentId) == 0) {
            throw new InvalidRequestException("이 문서는 읽을 수 있는 글자가 없어요. PDF를 다시 올려 주세요");
        }
        doc.markEmbeddingStarted();
        Document saved = documentRepository.save(doc);
        jobs.submit(documentId);
        // 동기 실행(테스트)이면 이미 끝났을 수 있어서 다시 읽는다
        return DocumentResponse.from(documentRepository.findById(documentId).orElse(saved));
    }

    public BackfillResult backfill() {
        List<Long> queued = new ArrayList<>();
        for (Long id : chunkRepository.findDocumentIdsWithPagesButNoChunks()) {
            Document doc = documentRepository.findById(id).orElse(null);
            if (doc == null || doc.getStatus() == DocumentStatus.PROCESSING) {
                continue;
            }
            doc.markEmbeddingStarted();
            documentRepository.save(doc);
            jobs.submit(id);
            queued.add(id);
        }
        log.info("임베딩 backfill: 작업 줄에 넣은 문서 {}", queued);
        return new BackfillResult(queued);
    }

    public record BackfillResult(List<Long> queued) {
    }
}
