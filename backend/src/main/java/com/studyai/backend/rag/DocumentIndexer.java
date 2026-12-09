package com.studyai.backend.rag;

import com.studyai.backend.document.DocumentPageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 페이지 텍스트 → 청킹 → 임베딩 → document_chunks 저장.
 * 문서 상태(DONE/FAILED)는 호출하는 쪽에서 바꾼다.
 */
@Slf4j
@Component
public class DocumentIndexer {

    private final DocumentPageRepository pageRepository;
    private final DocumentChunkRepository chunkRepository;
    private final EmbeddingClient embeddingClient;
    private final TextChunker chunker;

    public DocumentIndexer(DocumentPageRepository pageRepository,
                           DocumentChunkRepository chunkRepository,
                           EmbeddingClient embeddingClient,
                           @Value("${app.rag.chunk-target-chars}") int targetChars,
                           @Value("${app.rag.chunk-max-chars}") int maxChars,
                           @Value("${app.rag.chunk-overlap-chars}") int overlapChars) {
        this.pageRepository = pageRepository;
        this.chunkRepository = chunkRepository;
        this.embeddingClient = embeddingClient;
        this.chunker = new TextChunker(targetChars, maxChars, overlapChars);
    }

    public int index(long documentId, EmbeddingClient.ProgressListener listener) {
        List<TextChunker.Page> pages = pageRepository.findByDocumentIdOrderByPageNumber(documentId).stream()
                .map(p -> new TextChunker.Page(p.getPageNumber(), p.getContent()))
                .toList();
        return index(documentId, pages, listener);
    }

    /** @return 저장한 조각 수 */
    public int index(long documentId, List<TextChunker.Page> pages, EmbeddingClient.ProgressListener listener) {
        List<TextChunker.Chunk> chunks = chunker.split(PageTextCleaner.clean(pages));
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException("임베딩할 텍스트가 없어요");
        }

        long started = System.currentTimeMillis();
        List<float[]> vectors = embeddingClient.embedAll(chunks.stream().map(TextChunker.Chunk::text).toList(), listener);

        List<DocumentChunkRepository.NewChunk> rows = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            TextChunker.Chunk c = chunks.get(i);
            rows.add(new DocumentChunkRepository.NewChunk(c.pageNumber(), c.text(), vectors.get(i)));
        }
        chunkRepository.replaceAll(documentId, rows);

        log.info("임베딩 완료 documentId={} 페이지 {}개 → 조각 {}개, {}ms",
                documentId, pages.size(), chunks.size(), System.currentTimeMillis() - started);
        return chunks.size();
    }
}
