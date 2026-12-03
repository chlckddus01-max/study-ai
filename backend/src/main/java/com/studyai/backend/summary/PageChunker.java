package com.studyai.backend.summary;

import java.util.ArrayList;
import java.util.List;

/**
 * 페이지들을 "최대 maxChars 글자" 묶음으로 나눈다. 페이지 순서와 번호는 그대로 유지.
 * 한 페이지가 maxChars보다 길면 그 페이지만 여러 조각으로 자른다.
 */
public final class PageChunker {

    public record Page(int pageNumber, String text) {
    }

    /** 묶음 하나: fromPage~toPage쪽의 텍스트 */
    public record Chunk(int fromPage, int toPage, String text) {
    }

    private PageChunker() {
    }

    public static List<Chunk> split(List<Page> pages, int maxChars) {
        List<Chunk> chunks = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        int from = -1;
        int to = -1;

        for (Page page : pages) {
            String text = page.text().strip();
            if (text.isEmpty()) {
                continue;
            }
            // 페이지 하나가 너무 길면: 지금까지 모은 것을 내보내고, 그 페이지를 잘라 각각 묶음으로
            if (text.length() > maxChars) {
                if (!buf.isEmpty()) {
                    chunks.add(new Chunk(from, to, buf.toString()));
                    buf.setLength(0);
                }
                for (int i = 0; i < text.length(); i += maxChars) {
                    chunks.add(new Chunk(page.pageNumber(), page.pageNumber(),
                            text.substring(i, Math.min(text.length(), i + maxChars))));
                }
                from = -1;
                continue;
            }
            // 이 페이지를 더하면 넘친다 → 지금 묶음을 닫고 새 묶음 시작
            if (!buf.isEmpty() && buf.length() + text.length() > maxChars) {
                chunks.add(new Chunk(from, to, buf.toString()));
                buf.setLength(0);
            }
            if (buf.isEmpty()) {
                from = page.pageNumber();
            }
            // 페이지 경계를 AI가 알 수 있게 표시해 둔다
            buf.append("[").append(page.pageNumber()).append("쪽]\n").append(text).append("\n\n");
            to = page.pageNumber();
        }
        if (!buf.isEmpty()) {
            chunks.add(new Chunk(from, to, buf.toString()));
        }
        return chunks;
    }
}
