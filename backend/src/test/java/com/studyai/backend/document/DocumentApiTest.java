package com.studyai.backend.document;

import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
import org.springframework.web.context.WebApplicationContext;

import com.studyai.backend.storage.DocumentFileRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import com.studyai.backend.rag.FakeEmbeddings;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 업로드 → 저장 → 추출 → 조회를 실제 PostgreSQL(Docker)로 검증한다.
 * 각 테스트는 @Transactional로 끝나면 롤백되어 개발 DB에 데이터가 남지 않는다.
 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class DocumentApiTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    TestUsers testUsers;

    MockMvc mockMvc;

    User tester;
    Long groupId;

    // 그룹을 가진 사용자로 로그인: 모든 요청에 그 사용자의 토큰을 붙인다
    @BeforeEach
    void loginAsGroupOwner() {
        tester = testUsers.create("tester");
        groupId = testUsers.groupOwnedBy(tester);
        mockMvc = TestUsers.mockMvcWithToken(context, testUsers.bearer(tester));
    }

    @Autowired
    DocumentPageRepository pageRepository;

    @Autowired
    DocumentFileRepository fileRepository;

    // 업로드가 임베딩까지 하므로 임베딩 모델은 가짜로 (실제 Gemini 호출 없음)
    @MockitoBean
    EmbeddingModel embeddingModel;

    @BeforeEach
    void stubEmbeddings() {
        FakeEmbeddings.stub(embeddingModel);
    }

    @Test
    void uploadExtractsTextPerPageKeepingPageNumbers() throws Exception {
        // 1쪽, 3쪽에만 글자. 2쪽은 빈 페이지
        byte[] pdf = pdf("Process and Thread", null, "Context Switching");

        String body = mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("os.pdf", pdf)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("os.pdf"))
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.pageCount").value(3))
                .andExpect(jsonPath("$.userId").value(tester.getId()))
                .andExpect(jsonPath("$.groupId").value(groupId))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));

        // 빈 2쪽은 건너뛰고, 1쪽·3쪽은 원래 페이지 번호 그대로 저장
        assertThat(pageRepository.findByDocumentIdOrderByPageNumber(id))
                .extracting(DocumentPage::getPageNumber)
                .containsExactly(1, 3);

        mockMvc.perform(get("/api/documents/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pages.length()").value(2))
                .andExpect(jsonPath("$.pages[0].pageNumber").value(1))
                .andExpect(jsonPath("$.pages[0].text").value("Process and Thread"))
                .andExpect(jsonPath("$.pages[1].pageNumber").value(3))
                .andExpect(jsonPath("$.pages[1].text").value("Context Switching"));

        mockMvc.perform(get("/api/groups/{groupId}/documents", groupId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id)); // 최신순 → 방금 올린 게 맨 앞

        // 원본 파일은 DB(document_files)에 바이트 그대로 저장됨
        assertThat(fileRepository.findByDocumentId(id))
                .hasValueSatisfying(f -> {
                    assertThat(f.getContent()).isEqualTo(pdf);
                    assertThat(f.getSize()).isEqualTo(pdf.length);
                });
    }

    @Test
    void pdfWithoutTextIsFailed() throws Exception {
        mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("scan.pdf", pdf(null, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage").value(containsString("글자를 읽지 못했어요")));
    }

    @Test
    void brokenPdfIsFailed() throws Exception {
        byte[] broken = "%PDF-1.7 this is not really a pdf".getBytes();
        mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("broken.pdf", broken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage").value(containsString("PDF를 읽지 못했어요")));

        // 실패한 문서도 목록에 남는다
        mockMvc.perform(get("/api/groups/{groupId}/documents", groupId))
                .andExpect(jsonPath("$[*].status", hasItem("FAILED")));
    }

    @Test
    void nonPdfIsRejected() throws Exception {
        mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId)
                        .file(new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("PDF 파일만 올릴 수 있어요"));

        // 확장자만 .pdf인 가짜 파일
        mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("fake.pdf", "hello".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("PDF 파일만 올릴 수 있어요"));
    }

    @Test
    void tooLargeIsRejected() throws Exception {
        byte[] big = new byte[(int) DocumentService.MAX_FILE_SIZE + 1];
        System.arraycopy("%PDF-".getBytes(), 0, big, 0, 5);
        mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("big.pdf", big)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("10MB 이하 PDF만 올릴 수 있어요"));
    }

    @Test
    void unknownDocumentIs404() throws Exception {
        mockMvc.perform(get("/api/documents/{id}", 999_999_999))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/documents/{id}/file", 999_999_999))
                .andExpect(status().isNotFound());
    }

    @Test
    void macOsDecomposedKoreanFileNameIsNormalized() throws Exception {
        String nfd = java.text.Normalizer.normalize("대중영화.pdf", java.text.Normalizer.Form.NFD); // ㄷ+ㅐ+ㅈ+ㅜ+ㅇ…
        assertThat(nfd).isNotEqualTo("대중영화.pdf");
        mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile(nfd, pdf("Hello"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("대중영화.pdf"));
    }

    @Test
    void servesOriginalPdfInline() throws Exception {
        byte[] pdf = pdf("Hello");
        String body = mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("운영체제 1장.pdf", pdf)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));

        byte[] served = mockMvc.perform(get("/api/documents/{id}/file", id))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                // 한글 파일명은 RFC 5987 형식(filename*=UTF-8''...)으로 인코딩된다
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(header().string("Content-Disposition",
                        containsString("UTF-8''%EC%9A%B4%EC%98%81%EC%B2%B4%EC%A0%9C")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(served).isEqualTo(pdf); // 올린 파일과 바이트까지 같다
    }

    @Test
    void servesRequestedByteRangeOnly() throws Exception {
        byte[] pdf = pdf("Range test");
        String body = mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("range.pdf", pdf)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));

        // 전체 요청: 부분 요청이 된다고 알린다
        mockMvc.perform(get("/api/documents/{id}/file", id))
                .andExpect(status().isOk())
                .andExpect(header().string("Accept-Ranges", "bytes"));
        // 앞 100바이트만: 206 + 그 부분만
        byte[] part = mockMvc.perform(get("/api/documents/{id}/file", id).header("Range", "bytes=0-99"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string("Content-Range", "bytes 0-99/" + pdf.length))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(part).isEqualTo(java.util.Arrays.copyOfRange(pdf, 0, 100));
        // 파일보다 뒤를 요청하면 416
        mockMvc.perform(get("/api/documents/{id}/file", id).header("Range", "bytes=" + (pdf.length + 10) + "-"))
                .andExpect(status().isRequestedRangeNotSatisfiable());
    }

    @Test
    void controlCharactersInExtractedTextAreRemoved() {
        // 실제 사례: 암호화된 기출문제 PDF에서 NUL(0x00)이 섞여 나와 PostgreSQL 저장이 실패 → FAILED로 표시됐다
        assertThat(PdfTextExtractor.normalize("Process\u0000 and\u0007 Thread\u001F\nnext\tline"))
                .isEqualTo("Process and Thread\nnext line");
    }

    private static MockMultipartFile pdfFile(String name, byte[] content) {
        return new MockMultipartFile("file", name, "application/pdf", content);
    }

    /** 페이지마다 한 줄씩 글을 쓴 PDF를 만든다. null이면 빈 페이지 */
    private static byte[] pdf(String... pageTexts) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                doc.addPage(page);
                if (text != null) {
                    try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                        cs.beginText();
                        cs.setFont(font, 14);
                        cs.newLineAtOffset(72, 700);
                        cs.showText(text);
                        cs.endText();
                    }
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
