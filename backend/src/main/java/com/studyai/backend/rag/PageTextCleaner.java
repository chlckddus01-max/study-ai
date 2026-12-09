package com.studyai.backend.rag;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 임베딩 전 텍스트 정리 (원문 document_pages는 그대로 둔다).
 * 슬라이드 PDF는 제목이 "데 이 터 분 석"처럼 띄어 추출되고, 모든 쪽에 같은 머리말이 붙어 조각끼리 구분이 잘 안 된다.
 * 띄어진 글자는 붙이고, 여러 쪽의 첫/마지막 줄에 반복되는 머리말·꼬리말은 뺀다.
 */
public final class PageTextCleaner {

    private static final int MIN_REPEAT_PAGES = 3;
    /** 최소 3쪽, 그리고 전체의 15% 이상 반복되면 머리말로 본다 */
    private static final double MIN_REPEAT_RATIO = 0.15;
    private static final int MIN_HEADER_LENGTH = 4;

    // 한 글자씩 띄어진 한글 4자 이상 ("데 이 터 분 석"), 영문 대문자 3자 이상 ("P H M")
    private static final Pattern SPACED_HANGUL = Pattern.compile("(?<![가-힣])[가-힣](?: [가-힣]){3,}(?![가-힣])");
    private static final Pattern SPACED_CAPITALS = Pattern.compile("(?<![A-Za-z])[A-Z](?: [A-Z]){2,}(?![A-Za-z])");

    private PageTextCleaner() {
    }

    public static List<TextChunker.Page> clean(List<TextChunker.Page> pages) {
        Set<String> headers = findRepeatedHeaders(pages);
        return pages.stream()
                .map(p -> new TextChunker.Page(p.pageNumber(), cleanPage(p.text(), headers)))
                .toList();
    }

    private static String cleanPage(String text, Set<String> headers) {
        if (text == null) {
            return "";
        }
        return text.lines()
                .filter(line -> !headers.contains(line.strip()))
                .map(PageTextCleaner::joinSpacedLetters)
                .collect(Collectors.joining("\n"))
                .strip();
    }

    static Set<String> findRepeatedHeaders(List<TextChunker.Page> pages) {
        Map<String, Integer> counts = new HashMap<>();
        for (TextChunker.Page page : pages) {
            List<String> lines = page.text() == null ? List.of()
                    : page.text().lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
            // 한 줄뿐인 쪽은 그 줄이 본문이다
            if (lines.size() < 2) continue;
            for (String edge : Set.copyOf(Arrays.asList(lines.getFirst(), lines.getLast()))) {
                if (edge.length() >= MIN_HEADER_LENGTH) {
                    counts.merge(edge, 1, Integer::sum);
                }
            }
        }
        int threshold = Math.max(MIN_REPEAT_PAGES, (int) Math.ceil(pages.size() * MIN_REPEAT_RATIO));
        return counts.entrySet().stream()
                .filter(e -> e.getValue() >= threshold)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /** "데 이 터 분 석 과 정" → "데이터분석과정", "P H M" → "PHM" */
    static String joinSpacedLetters(String line) {
        return removeSpacesIn(removeSpacesIn(line, SPACED_HANGUL), SPACED_CAPITALS);
    }

    private static String removeSpacesIn(String text, Pattern pattern) {
        Matcher m = pattern.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group().replace(" ", "")));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
