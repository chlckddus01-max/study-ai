package com.studyai.backend.document;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Spring AI PDF 리더로 페이지별 텍스트를 뽑는다. */
@Component
public class PdfTextExtractor {

    public record PageText(int pageNumber, String text) {
    }

    public record Result(int pageCount, List<PageText> pages) {
    }

    public Result extract(Path pdfPath) throws IOException {
        // 전체 페이지 수: 리더는 글자 없는 페이지를 건너뛰므로 PDFBox로 따로 센다.
        int pageCount;
        try (PDDocument pdf = Loader.loadPDF(pdfPath.toFile())) {
            pageCount = pdf.getNumberOfPages();
        }

        // 기본 설정 = 1페이지당 Document 1개. 각 Document의 metadata["page_number"]에 원래 페이지 번호가 들어 있다.
        PagePdfDocumentReader reader = new PagePdfDocumentReader(new FileSystemResource(pdfPath));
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
