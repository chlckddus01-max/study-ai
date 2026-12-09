package com.studyai.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageTextCleanerTest {

    @Test
    void joinsLetterSpacedHangulAndCapitals() {
        assertThat(PageTextCleaner.joinSpacedLetters("데 이 터 분 석 과 정")).isEqualTo("데이터분석과정");
        assertThat(PageTextCleaner.joinSpacedLetters("데 이 터 분 석 적 용 사 례 : P H M"))
                .isEqualTo("데이터분석적용사례 : PHM");
        // 실제 슬라이드 사례: 숫자는 건드리지 않는다
        assertThat(PageTextCleaner.joinSpacedLetters("0 2 데 이 터 의 특 징")).isEqualTo("0 2 데이터의특징");
    }

    @Test
    void leavesNormalSentencesAlone() {
        String normal = "데이터를 적절한 방법으로 수집하고 정제한 후, 패턴을 탐색한다";
        assertThat(PageTextCleaner.joinSpacedLetters(normal)).isEqualTo(normal);
        // 한 글자 단어가 3개까지 이어지는 정도는 그대로 ("이 두 개 값")
        assertThat(PageTextCleaner.joinSpacedLetters("그 중 첫 번째")).isEqualTo("그 중 첫 번째");
        assertThat(PageTextCleaner.joinSpacedLetters("가 나 다 라마")).isEqualTo("가 나 다 라마");
        assertThat(PageTextCleaner.joinSpacedLetters("I am A B")).isEqualTo("I am A B");
    }

    @Test
    void removesHeaderRepeatedOnManyPagesButKeepsBody() {
        List<TextChunker.Page> pages = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            String header = i <= 5 ? "데이터 분석의 이해 오픈소스 기반 데이터분석 01" : "오픈소스의 이해 오픈소스 기반 데이터분석 01";
            pages.add(new TextChunker.Page(i, header + "\n본문 " + i + "쪽 내용\n" + i));
        }

        List<TextChunker.Page> cleaned = PageTextCleaner.clean(pages);

        assertThat(cleaned.getFirst().text()).isEqualTo("본문 1쪽 내용\n1");
        assertThat(cleaned.getLast().text()).isEqualTo("본문 10쪽 내용\n10");
        assertThat(cleaned).extracting(TextChunker.Page::pageNumber).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    }

    @Test
    void doesNotRemoveLinesInShortDocumentsOrInTheMiddleOfPages() {
        // 같은 줄이 2쪽에만 나오면 머리말로 보지 않는다 (최소 3쪽)
        List<TextChunker.Page> two = List.of(
                new TextChunker.Page(1, "프로세스와 스레드\n내용 A"),
                new TextChunker.Page(2, "프로세스와 스레드\n내용 B"));
        assertThat(PageTextCleaner.clean(two)).extracting(TextChunker.Page::text)
                .containsExactly("프로세스와 스레드\n내용 A", "프로세스와 스레드\n내용 B");

        // 페이지 가운데 줄은 여러 번 나와도 본문이다
        List<TextChunker.Page> middle = List.of(
                new TextChunker.Page(1, "제목1\n정의: 반복되는 문장\n끝1"),
                new TextChunker.Page(2, "제목2\n정의: 반복되는 문장\n끝2"),
                new TextChunker.Page(3, "제목3\n정의: 반복되는 문장\n끝3"));
        assertThat(PageTextCleaner.findRepeatedHeaders(middle)).isEmpty();
    }

    @Test
    void singleLinePagesAreBodyNotHeader() {
        List<TextChunker.Page> same = List.of(
                new TextChunker.Page(1, "Operating systems manage processes"),
                new TextChunker.Page(2, "Operating systems manage processes"),
                new TextChunker.Page(3, "Operating systems manage processes"));
        assertThat(PageTextCleaner.findRepeatedHeaders(same)).isEmpty();
    }
}
