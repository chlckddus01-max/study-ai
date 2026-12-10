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

    @Test
    void shortTitleChunksGiveWayToChunksWithContent() {
        String body = "데이터를 수집하고 정제한 뒤 패턴을 탐색하고 모델링하여 결과를 해석한다. ".repeat(2);
        // 제목 조각들이 가장 비슷한 내용 조각(0.80)보다는 덜 비슷하다 → 내용 조각에 자리를 내준다
        List<ScoredChunk> candidates = List.of(
                new ScoredChunk(13, body, 0.80),
                new ScoredChunk(12, "02 데이터의특징과데이터분석과정", 0.79),
                new ScoredChunk(9, "데이터분석의발전과정", 0.78),
                new ScoredChunk(14, body, 0.70),
                new ScoredChunk(15, body, 0.69));

        assertThat(DocumentChatService.preferSubstantialChunks(candidates, 3, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(13, 14, 15);
    }

    @Test
    void shortChunksStillFillWhenNotEnoughContent() {
        List<ScoredChunk> candidates = List.of(
                new ScoredChunk(1, "목차", 0.9),
                new ScoredChunk(2, "x".repeat(60), 0.8),
                new ScoredChunk(3, "표지", 0.7));

        // 내용 있는 조각은 1개뿐 → 나머지는 짧은 조각으로 채우고, 비슷한 순서로 정렬
        assertThat(DocumentChatService.preferSubstantialChunks(candidates, 3, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(1, 2, 3);
    }

    @Test
    void shortChunkStaysWhenItIsTheBestMatch() {
        // "데이터 분석의 4단계는?" → 제목 슬라이드가 어떤 내용 조각보다도 더 비슷하면 남긴다
        String body = "x".repeat(60);
        List<ScoredChunk> candidates = List.of(
                new ScoredChunk(6, "데이터분석의 4 단 계\n설명적 분석", 0.85),
                new ScoredChunk(13, body, 0.81),
                new ScoredChunk(12, "02 데이터의특징과데이터분석과정", 0.80), // 내용 조각보다 덜 비슷 → 밀림
                new ScoredChunk(16, body, 0.77),
                new ScoredChunk(5, body, 0.74));

        assertThat(DocumentChatService.preferSubstantialChunks(candidates, 3, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(6, 13, 16);
    }
}
