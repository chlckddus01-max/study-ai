package com.studyai.backend.rag;

import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentPageRepository;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.document.DocumentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmbeddingJobQueueTest {

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentChunkRepository chunks = mock(DocumentChunkRepository.class);
    private final DocumentIndexer indexer = mock(DocumentIndexer.class);
    private final EmbeddingJobQueue queue = new EmbeddingJobQueue(
            documents, mock(DocumentPageRepository.class), chunks, indexer, mock(ApplicationEventPublisher.class),
            false, false);
    private final Document doc = Document.uploaded("a.pdf", 1L, 1L);

    @Test
    void reportsProgressFrom10To99ThenDone() {
        when(documents.findById(1L)).thenReturn(Optional.of(doc));
        // 임베딩이 조각 60개를 20개씩 3번에 나눠 처리했다고 가정
        when(indexer.index(eq(1L), any(EmbeddingClient.ProgressListener.class))).thenAnswer(inv -> {
            EmbeddingClient.ProgressListener listener = inv.getArgument(1);
            listener.onProgress(20, 60);
            listener.onProgress(40, 60);
            listener.onProgress(60, 60);
            return 60;
        });

        queue.submit(1L);

        var order = inOrder(documents);
        order.verify(documents).updateProgress(1L, 40);  // 10 + 90 × 1/3
        order.verify(documents).updateProgress(1L, 70);  // 10 + 90 × 2/3
        order.verify(documents).updateProgress(1L, 99);  // 100은 저장까지 끝나 DONE이 될 때
        order.verify(documents).save(doc);
        assertThat(doc.getStatus()).isEqualTo(DocumentStatus.DONE);
        assertThat(doc.getProgress()).isEqualTo(100);
    }

    @Test
    void failureWithoutOldChunksMarksFailed() {
        when(documents.findById(1L)).thenReturn(Optional.of(doc));
        when(indexer.index(anyLong(), any(EmbeddingClient.ProgressListener.class)))
                .thenThrow(new IllegalStateException("429"));

        queue.submit(1L);

        assertThat(doc.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(doc.getErrorMessage()).isEqualTo(Document.EMBEDDING_FAILED_MESSAGE);
        verify(documents, never()).updateProgress(anyLong(), anyInt());
    }

    @Test
    void failureWithOldChunksKeepsDocumentUsable() {
        when(documents.findById(1L)).thenReturn(Optional.of(doc));
        when(indexer.index(anyLong(), any(EmbeddingClient.ProgressListener.class)))
                .thenThrow(new IllegalStateException("429"));
        when(chunks.countByDocumentId(1L)).thenReturn(5);

        queue.submit(1L);

        assertThat(doc.getStatus()).isEqualTo(DocumentStatus.DONE);
    }
}
