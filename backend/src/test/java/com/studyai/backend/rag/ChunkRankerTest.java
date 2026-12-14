package com.studyai.backend.rag;

import com.studyai.backend.rag.DocumentChunkRepository.ScoredChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChunkRankerTest {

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

        assertThat(ChunkRanker.preferSubstantialChunks(candidates, 3, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(13, 14, 15);
    }

    @Test
    void shortChunksStillFillWhenNotEnoughContent() {
        List<ScoredChunk> candidates = List.of(
                new ScoredChunk(1, "목차", 0.9),
                new ScoredChunk(2, "x".repeat(60), 0.8),
                new ScoredChunk(3, "표지", 0.7));

        // 내용 있는 조각은 1개뿐 → 나머지는 짧은 조각으로 채우고, 비슷한 순서로 정렬
        assertThat(ChunkRanker.preferSubstantialChunks(candidates, 3, 50))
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

        assertThat(ChunkRanker.preferSubstantialChunks(candidates, 3, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(6, 13, 16);
    }

    @Test
    void keywordMatchMovesUpCloseVectorResult() {
        // 벡터로는 2위지만 질문의 용어("벨레이디")가 들어 있는 조각이 1위로 올라온다
        List<ScoredChunk> byVector = List.of(
                new ScoredChunk(4, "교착 상태는 둘 이상의 프로세스가 서로 상대의 자원을 기다리는 상태다. ".repeat(2), 0.71),
                new ScoredChunk(5, "FIFO는 프레임을 늘렸는데 폴트가 늘어나는 벨레이디의 모순이 생길 수 있다. ".repeat(2), 0.70),
                new ScoredChunk(1, "운영체제는 하드웨어와 응용 프로그램 사이에서 자원을 관리한다. ".repeat(2), 0.60));

        assertThat(ChunkRanker.rank("벨레이디의 모순이 뭐야?", byVector, false, 3, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(4, 5, 1);
        assertThat(ChunkRanker.rank("벨레이디의 모순이 뭐야?", byVector, true, 3, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(5, 4, 1);
    }

    @Test
    void withoutKeywordMatchVectorOrderStays() {
        List<ScoredChunk> byVector = List.of(
                new ScoredChunk(2, "x".repeat(60), 0.8),
                new ScoredChunk(3, "y".repeat(60), 0.7));

        assertThat(ChunkRanker.rank("전혀 관계없는 질문", byVector, true, 2, 50))
                .extracting(ScoredChunk::pageNumber).containsExactly(2, 3);
    }
}
