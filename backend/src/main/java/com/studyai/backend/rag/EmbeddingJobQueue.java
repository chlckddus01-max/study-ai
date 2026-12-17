package com.studyai.backend.rag;

import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentPageRepository;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.document.DocumentStatus;
import com.studyai.backend.notification.NotificationEvents.EmbeddingFinished;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * 임베딩 백그라운드 큐. 요청 제한으로 재시도가 길어질 수 있어서 업로드 요청과 분리하고, 진행률을 documents.progress에 남긴다.
 * 요청 제한과 메모리(512MB) 때문에 스레드 1개로 순서대로 처리한다. 인스턴스가 늘어나면 Redis 큐로 옮긴다.
 */
@Slf4j
@Component
public class EmbeddingJobQueue {

    private static final int QUEUE_CAPACITY = 100;

    private final DocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final DocumentChunkRepository chunkRepository;
    private final DocumentIndexer indexer;
    private final TaskExecutor executor;
    private final boolean resumeOnStartup;
    private final ApplicationEventPublisher events; // 끝났을 때 올린 사람에게 알림 (NotificationEventListener)

    public EmbeddingJobQueue(DocumentRepository documentRepository,
                             DocumentPageRepository pageRepository,
                             DocumentChunkRepository chunkRepository,
                             DocumentIndexer indexer,
                             ApplicationEventPublisher events,
                             @Value("${app.rag.async-indexing:true}") boolean async,
                             @Value("${app.rag.resume-on-startup:true}") boolean resumeOnStartup) {
        this.documentRepository = documentRepository;
        this.pageRepository = pageRepository;
        this.chunkRepository = chunkRepository;
        this.indexer = indexer;
        this.resumeOnStartup = resumeOnStartup;
        this.events = events;
        this.executor = async ? singleThreadExecutor() : new SyncTaskExecutor();
    }

    private static ThreadPoolTaskExecutor singleThreadExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(1);
        ex.setMaxPoolSize(1);
        ex.setQueueCapacity(QUEUE_CAPACITY);
        ex.setThreadNamePrefix("embedding-");
        ex.initialize();
        return ex;
    }

    /** 호출 전에 문서를 PROCESSING으로 저장해 둘 것. 큐가 가득 차면 FAILED로 표시한다 */
    public void submit(long documentId) {
        try {
            executor.execute(() -> run(documentId));
        } catch (TaskRejectedException e) {
            log.warn("임베딩 대기열이 가득 참 documentId={}", documentId);
            documentRepository.findById(documentId).ifPresent(doc -> {
                doc.markFailed("처리 대기 중인 문서가 너무 많아요. 잠시 후 다시 시도해 주세요");
                documentRepository.save(doc);
                events.publishEvent(new EmbeddingFinished(documentId, false));
            });
        }
    }

    void run(long documentId) {
        int[] lastPercent = {Document.EXTRACTED_PROGRESS};
        boolean success;
        try {
            indexer.index(documentId, (done, total) -> {
                // 10%(추출 완료) ~ 99%. 100%는 저장까지 끝나 DONE이 될 때
                int percent = Document.EXTRACTED_PROGRESS + (100 - Document.EXTRACTED_PROGRESS) * done / total;
                percent = Math.min(percent, 99);
                if (percent != lastPercent[0]) {
                    documentRepository.updateProgress(documentId, percent);
                    lastPercent[0] = percent;
                }
            });
            success = true;
        } catch (RuntimeException e) {
            log.warn("임베딩 실패 documentId={}: {}", documentId, e.toString());
            success = false;
        }

        Document doc = documentRepository.findById(documentId).orElse(null);
        if (doc == null) {
            return;
        }
        // 재임베딩이 실패해도 이전 조각이 남아 있으면 질문은 가능하다
        boolean done = success || chunkRepository.countByDocumentId(documentId) > 0;
        if (done) {
            doc.markDone();
        } else {
            doc.markFailed(Document.EMBEDDING_FAILED_MESSAGE);
        }
        documentRepository.save(doc);
        // 저장(커밋)이 끝난 뒤 보낸다. 알림이 실패해도 문서 상태에는 영향이 없다
        events.publishEvent(new EmbeddingFinished(documentId, done));
    }

    /** 임베딩 도중 재시작돼 PROCESSING으로 남은 문서를 다시 큐에 넣는다 */
    @EventListener(ApplicationReadyEvent.class)
    public void resumeInterrupted() {
        if (!resumeOnStartup) {
            return;
        }
        for (Document doc : documentRepository.findByStatus(DocumentStatus.PROCESSING)) {
            if (pageRepository.countByDocumentId(doc.getId()) > 0) {
                log.info("중단된 임베딩 다시 시작 documentId={}", doc.getId());
                doc.markEmbeddingStarted();
                documentRepository.save(doc);
                submit(doc.getId());
            } else {
                doc.markFailed("처리 중에 서버가 재시작됐어요. PDF를 다시 올려 주세요");
                documentRepository.save(doc);
                events.publishEvent(new EmbeddingFinished(doc.getId(), false));
            }
        }
    }

    @PreDestroy
    void shutdown() {
        if (executor instanceof ThreadPoolTaskExecutor ex) {
            ex.shutdown(); // 중단된 작업은 다음 시작 때 resumeInterrupted가 이어서 처리
        }
    }
}
