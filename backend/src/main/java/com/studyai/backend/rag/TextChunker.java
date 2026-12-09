package com.studyai.backend.rag;

import java.util.ArrayList;
import java.util.List;

/**
 * 페이지 텍스트를 검색용 조각으로 나눈다.
 * 조각은 페이지를 넘지 않아서 출처 페이지가 하나로 정해진다. 긴 페이지는 targetChars 근처의 문단/줄/문장 경계에서 자르고,
 * 경계에 걸친 내용을 놓치지 않도록 overlapChars만큼 겹친다. (크기를 정한 이유는 docs/rag.md)
 */
public class TextChunker {

    public record Page(int pageNumber, String text) {
    }

    public record Chunk(int pageNumber, String text) {
    }

    /** 자를 위치 후보. 앞에 있을수록 우선 */
    private static final String[][] SEPARATORS = {
            {"\n\n"},
            {"\n"},
            {". ", "? ", "! ", "다. ", "요. ", "。"},
            {" "},
    };

    private final int targetChars;
    private final int maxChars;
    private final int overlapChars;

    public TextChunker(int targetChars, int maxChars, int overlapChars) {
        if (targetChars <= 0 || maxChars < targetChars || overlapChars < 0 || overlapChars >= targetChars / 2) {
            throw new IllegalArgumentException("청킹 설정이 잘못됐어요: target=%d, max=%d, overlap=%d"
                    .formatted(targetChars, maxChars, overlapChars));
        }
        this.targetChars = targetChars;
        this.maxChars = maxChars;
        this.overlapChars = overlapChars;
    }

    public List<Chunk> split(List<Page> pages) {
        List<Chunk> chunks = new ArrayList<>();
        for (Page page : pages) {
            for (String text : splitPage(page.text() == null ? "" : page.text().strip())) {
                chunks.add(new Chunk(page.pageNumber(), text));
            }
        }
        return chunks;
    }

    List<String> splitPage(String text) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            if (text.length() - start <= maxChars) {
                addIfNotBlank(parts, text.substring(start));
                break;
            }
            int end = findBreak(text, start);
            addIfNotBlank(parts, text.substring(start, end));
            start = nextStart(text, start, end);
        }
        return parts;
    }

    /**
     * [start + targetChars/2, start + maxChars] 안에서 우선순위가 높은 구분자 중 targetChars에 가장 가까운 위치.
     * 구분자가 없으면 maxChars에서 자른다.
     */
    private int findBreak(String text, int start) {
        int lo = start + targetChars / 2;
        int hi = Math.min(text.length(), start + maxChars);
        int ideal = start + targetChars;

        for (String[] group : SEPARATORS) {
            int best = -1;
            for (String sep : group) {
                for (int i = text.indexOf(sep, lo - sep.length()); i != -1 && i + sep.length() <= hi;
                     i = text.indexOf(sep, i + 1)) {
                    int cut = i + sep.length();
                    if (cut < lo) continue;
                    if (best == -1 || Math.abs(cut - ideal) < Math.abs(best - ideal)) {
                        best = cut;
                    }
                }
            }
            if (best != -1) {
                return best;
            }
        }
        return hi;
    }

    /** end에서 overlapChars만큼 앞으로 간 뒤, 단어 중간에서 시작하지 않도록 다음 공백 뒤로 맞춘다 */
    private int nextStart(String text, int start, int end) {
        if (overlapChars == 0) {
            return end;
        }
        int next = Math.max(start + 1, end - overlapChars);
        int space = indexOfWhitespace(text, next, end);
        return space == -1 ? next : space + 1;
    }

    private static int indexOfWhitespace(String text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static void addIfNotBlank(List<String> parts, String text) {
        String stripped = text.strip();
        if (!stripped.isEmpty()) {
            parts.add(stripped);
        }
    }
}
