package com.studyai.backend.document;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

/** Spring AI PDF 리더로 페이지별 텍스트를 뽑는다. */
@Component
public class PdfTextExtractor {

    public record PageText(int pageNumber, String text) {
    }

    public record Result(int pageCount, List<PageText> pages) {
    }

    public Result extract(byte[] pdf) throws IOException {
        // 전체 페이지 수: 리더는 글자 없는 페이지를 건너뛰므로 PDFBox로 따로 센다.
        int pageCount;
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            pageCount = doc.getNumberOfPages();
        }

        // 기본 설정 = 1페이지당 Document 1개. 각 Document의 metadata["page_number"]에 원래 페이지 번호가 들어 있다.
        PagePdfDocumentReader reader = new PagePdfDocumentReader(new ByteArrayResource(pdf));
        List<PageText> pages = reader.get().stream()
                .map(doc -> new PageText(
                        ((Number) doc.getMetadata().get(PagePdfDocumentReader.METADATA_START_PAGE_NUMBER)).intValue(),
                        normalize(doc.getText())))
                .filter(p -> !p.text().isEmpty())
                .toList();
        return new Result(pageCount, pages);
    }

    /**
     * 리더는 원본 레이아웃을 공백으로 흉내 내서 "   Process      and    Thread      " 같은 텍스트를 준다.
     * 요약·임베딩에 쓸 때 토큰 낭비가 되므로: 줄 안의 연속 공백 → 한 칸, 줄 앞뒤 공백 제거, 빈 줄 여러 개 → 하나.
     */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        // 제어 문자 제거: 일부 PDF(암호화·특수 폰트)는 추출 텍스트에 NUL(\u0000) 같은 보이지 않는 문자가 섞여 나온다.
        // PostgreSQL text 컬럼은 NUL을 저장하지 못해(invalid byte sequence 0x00) 저장 자체가 실패하므로 여기서 지운다.
        // 줄바꿈(\n, \r)과 탭(\t)은 아래 정리에 필요하므로 남긴다.
        text = text.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "");
        return text.lines()
                .map(line -> line.replaceAll("[ \\t\\u00A0]+", " ").strip())
                .reduce(new StringBuilder(), (sb, line) -> {
                    boolean lastBlank = sb.isEmpty() || sb.toString().endsWith("\n\n");
                    if (line.isEmpty()) {
                        if (!lastBlank) sb.append('\n');   // 빈 줄은 최대 하나만
                    } else {
                        sb.append(line).append('\n');
                    }
                    return sb;
                }, StringBuilder::append)
                .toString()
                .strip();
    }
}
