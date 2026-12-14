package com.studyai.backend.chat;

import com.studyai.backend.rag.DocumentChunkRepository.ScoredChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.studyai.backend.chat.DocumentChatService.selectSources;
import static org.assertj.core.api.Assertions.assertThat;

class DocumentChatServiceTest {

    // 검색 결과: 비슷한 순서로 5쪽, 3쪽, 5쪽(같은 페이지의 다른 조각), 8쪽
    private static final List<ScoredChunk> CHUNKS = List.of(
            new ScoredChunk(5, "a", 0.9), new ScoredChunk(3, "b", 0.8),
            new ScoredChunk(5, "c", 0.7), new ScoredChunk(8, "d", 0.6));

    @Test
    void citedPagesInAnswerOrder() {
        assertThat(selectSources("스레드는 … (3쪽). 프로세스는 … (5쪽, 3쪽)", CHUNKS)).containsExactly(3, 5);
    }

    @Test
    void citedPageThatWasNotRetrievedIsIgnored() {
        // AI가 자료에 없는 쪽 번호를 지어내도 출처에 들어가지 않는다
        assertThat(selectSources("… (99쪽) … (8 쪽)", CHUNKS)).containsExactly(8);
    }

    @Test
    void listAndRangeCitationsAreExpanded() {
        // "(5, 8쪽)" → 5, 8 / "(3~5쪽)" → 3, 4, 5 중 검색된 3, 5만
        assertThat(selectSources("… (5, 8쪽) …", CHUNKS)).containsExactly(5, 8);
        assertThat(selectSources("… (3~5쪽) …", CHUNKS)).containsExactly(3, 5);
        assertThat(selectSources("… (8-3쪽) … (99999999999쪽)", CHUNKS)).containsExactly(5, 3, 8);
    }

    @Test
    void notFoundHasNoSources() {
        assertThat(selectSources(RagChatAi.NOT_FOUND, CHUNKS)).isEmpty();
    }

    @Test
    void withoutCitationsAllRetrievedPagesBySimilarity() {
        assertThat(selectSources("프로세스는 실행 중인 프로그램이에요.", CHUNKS)).containsExactly(5, 3, 8);
    }

    @Test
    void userMessageLabelsEachChunkWithItsPage() {
        String message = RagChatAi.buildUserMessage(" 스레드란? ", List.of(new ScoredChunk(3, "Thread {x}", 0.9)));
        assertThat(message).isEqualTo("<자료>\n[3쪽]\nThread {x}\n\n</자료>\n\n질문: 스레드란?");
    }
}
