package com.studyai.backend.summary;

import com.studyai.backend.summary.PageChunker.Chunk;
import com.studyai.backend.summary.PageChunker.Page;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageChunkerTest {

    @Test
    void groupsPagesUntilLimitKeepingPageRanges() {
        List<Page> pages = List.of(
                new Page(1, "a".repeat(40)),
                new Page(2, "b".repeat(40)),
                new Page(3, "c".repeat(40)),
                new Page(4, "d".repeat(40)));

        // 페이지 표시("[1쪽]\n")까지 합쳐 한 묶음에 2쪽씩 들어가는 크기
        List<Chunk> chunks = PageChunker.split(pages, 110);

        assertThat(chunks).extracting(Chunk::fromPage, Chunk::toPage)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, 2), org.assertj.core.groups.Tuple.tuple(3, 4));
        assertThat(chunks.getFirst().text()).contains("[1쪽]", "[2쪽]").doesNotContain("[3쪽]");
    }

    @Test
    void shortDocumentIsOneChunk() {
        List<Chunk> chunks = PageChunker.split(List.of(new Page(1, "hello"), new Page(2, "world")), 1000);
        assertThat(chunks).hasSize(1);
        assertThat(chunks.getFirst().fromPage()).isEqualTo(1);
        assertThat(chunks.getFirst().toPage()).isEqualTo(2);
    }

    @Test
    void veryLongPageIsSplitAndBlankPagesSkipped() {
        List<Page> pages = List.of(
                new Page(1, "x".repeat(25)),
                new Page(2, "   "),
                new Page(3, "y".repeat(10)));

        List<Chunk> chunks = PageChunker.split(pages, 10);

        // 1쪽(25자) → 10+10+5 세 조각, 2쪽(공백)은 건너뜀, 3쪽은 따로
        assertThat(chunks).extracting(Chunk::fromPage).containsExactly(1, 1, 1, 3);
        assertThat(chunks.subList(0, 3)).extracting(c -> c.text().length()).containsExactly(10, 10, 5);
    }
}
