package com.studyai.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextChunkerTest {

    private final TextChunker chunker = new TextChunker(800, 1000, 150);

    @Test
    void shortPagesBecomeOneChunkEachAndKeepPageNumbers() {
        List<TextChunker.Chunk> chunks = chunker.split(List.of(
                new TextChunker.Page(1, "Process and Thread"),
                new TextChunker.Page(3, "  Context Switching  "),
                new TextChunker.Page(4, "   ")));  // 공백뿐인 페이지는 버린다

        assertThat(chunks).containsExactly(
                new TextChunker.Chunk(1, "Process and Thread"),
                new TextChunker.Chunk(3, "Context Switching"));
    }

    @Test
    void chunksNeverCrossPages() {
        // 짧은 페이지 둘을 합치면 1000자 이하지만, 출처 페이지를 하나로 정하기 위해 합치지 않는다
        List<TextChunker.Chunk> chunks = chunker.split(List.of(
                new TextChunker.Page(1, "a".repeat(300)),
                new TextChunker.Page(2, "b".repeat(300))));
        assertThat(chunks).extracting(TextChunker.Chunk::pageNumber).containsExactly(1, 2);
    }

    @Test
    void longPageIsSplitAtParagraphBoundaryNearTarget() {
        String para1 = sentence("첫 문단", 700);  // 약 700자
        String para2 = sentence("둘째 문단", 700);
        List<String> parts = chunker.splitPage(para1 + "\n\n" + para2);

        assertThat(parts).hasSize(2);
        assertThat(parts.get(0)).isEqualTo(para1);          // 문단 경계에서 잘림
        assertThat(parts.get(1)).endsWith(para2);
        assertThat(parts).allSatisfy(p -> assertThat(p.length()).isLessThanOrEqualTo(1000));
    }

    @Test
    void consecutiveChunksOverlapSoBoundaryTextIsInBoth() {
        // 문단 구분 없이 긴 글 → 문장 경계에서 자르고, 앞 조각의 끝 약 150자가 다음 조각 앞에 다시 들어간다
        String text = sentence("운영체제는 프로세스를 관리한다", 3000);
        List<String> parts = chunker.splitPage(text);

        assertThat(parts.size()).isBetween(3, 5);
        assertThat(parts).allSatisfy(p -> assertThat(p.length()).isLessThanOrEqualTo(1000));
        for (int i = 1; i < parts.size(); i++) {
            String prevTail = parts.get(i - 1).substring(parts.get(i - 1).length() - 60);
            assertThat(parts.get(i)).as("조각 %d가 앞 조각의 끝을 포함", i).contains(prevTail);
        }
        // 첫 조각은 문장 끝(마침표)에서 잘린다
        assertThat(parts.getFirst()).endsWith(".");
    }

    @Test
    void textWithoutAnySeparatorIsCutAtMaxChars() {
        List<String> parts = chunker.splitPage("가".repeat(2500));
        assertThat(parts).allSatisfy(p -> assertThat(p.length()).isLessThanOrEqualTo(1000));
        assertThat(String.join("", parts).length()).isGreaterThanOrEqualTo(2500); // 겹침이 있어서 원문보다 길거나 같다
    }

    @Test
    void invalidSettingsAreRejected() {
        assertThatThrownBy(() -> new TextChunker(800, 500, 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TextChunker(800, 1000, 400)).isInstanceOf(IllegalArgumentException.class);
    }

    /** "주어 1. 주어 2. …" 처럼 마침표로 끝나는 문장을 length자 근처까지 반복 */
    private static String sentence(String subject, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; sb.length() < length; i++) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(subject).append(' ').append(i).append('.');
        }
        return sb.toString();
    }
}
