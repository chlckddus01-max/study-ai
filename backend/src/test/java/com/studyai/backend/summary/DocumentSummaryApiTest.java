package com.studyai.backend.summary;

import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
import org.springframework.web.context.WebApplicationContext;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import com.studyai.backend.rag.FakeEmbeddings;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.ai.embedding.EmbeddingModel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 요약 API를 실제 PostgreSQL로 검증한다. AI(SummaryAi)만 가짜로 바꿔 호출 횟수·인자를 확인한다.
 * chunk-chars를 300으로 작게 줘서, 짧은 PDF로도 "나눠 요약하기"를 재현한다.
 */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key", "app.summary.chunk-chars=300"})
@AutoConfigureMockMvc
@Transactional
class DocumentSummaryApiTest {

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

    @MockitoBean
    SummaryAi ai;

    // 업로드가 임베딩까지 하므로 임베딩 모델은 가짜로 (실제 Gemini 호출 없음)
    @MockitoBean
    EmbeddingModel embeddingModel;

    @BeforeEach
    void stubEmbeddings() {
        FakeEmbeddings.stub(embeddingModel);
    }

    private static final SummaryAi.SummaryResult RESULT = new SummaryAi.SummaryResult(
            List.of("- 첫째 요점", "2. 둘째 요점", "셋째 요점", "", "넷째", "다섯째", "여섯째(잘림)"),
            List.of(new KeyConcept("프로세스", "실행 중인 프로그램"), new KeyConcept(" ", "이름 없는 개념은 버림")));

    @Test
    void shortDocumentIsSummarizedOnceAndThenServedFromDb() throws Exception {
        long id = upload(pdf("Process and Thread"));
        when(ai.summarizeFinal(anyString(), eq(false))).thenReturn(RESULT);

        mockMvc.perform(post("/api/documents/{id}/summary", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(false))
                .andExpect(jsonPath("$.chunkCount").value(1))
                // "- ", "2. " 같은 기호 제거, 빈 줄 제거, 최대 5줄
                .andExpect(jsonPath("$.summary.length()").value(5))
                .andExpect(jsonPath("$.summary[0]").value("첫째 요점"))
                .andExpect(jsonPath("$.summary[1]").value("둘째 요점"))
                .andExpect(jsonPath("$.concepts.length()").value(1))
                .andExpect(jsonPath("$.concepts[0].name").value("프로세스"));

        // 두 번째 요청: 저장된 요약을 그대로 → AI는 처음 한 번만 호출됨
        mockMvc.perform(post("/api/documents/{id}/summary", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(true))
                .andExpect(jsonPath("$.summary[0]").value("첫째 요점"));

        verify(ai, times(1)).summarizeFinal(contains("Process and Thread"), eq(false));
        verify(ai, never()).summarizeSection(anyString(), anyInt(), anyInt());
    }

    @Test
    void longDocumentIsSummarizedInChunksThenCombined() throws Exception {
        // 페이지마다 약 120자 → 300자 묶음에 2쪽씩 → 6쪽이면 3묶음
        String line = "Operating systems manage processes, memory and files. ".repeat(2);
        long id = upload(pdf(line, line, line, line, line, line));
        when(ai.summarizeSection(anyString(), anyInt(), anyInt())).thenReturn("- part");
        when(ai.summarizeFinal(anyString(), eq(true))).thenReturn(RESULT);

        mockMvc.perform(post("/api/documents/{id}/summary", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunkCount").value(3));

        // ② 묶음마다 부분 요약 (페이지 범위 유지)
        verify(ai).summarizeSection(anyString(), eq(1), eq(2));
        verify(ai).summarizeSection(anyString(), eq(3), eq(4));
        verify(ai).summarizeSection(anyString(), eq(5), eq(6));
        // ③ 부분 요약들을 합쳐 최종 요약 (재료가 부분 요약이라는 표시 true)
        verify(ai).summarizeFinal(contains("[5~6쪽 요약]"), eq(true));
        verify(ai, never()).summarizeFinal(anyString(), eq(false));
    }

    @Test
    void longPartialSummariesAreShrunkBeforeFinalButRoundsAreBounded() throws Exception {
        String line = "Operating systems manage processes, memory and files. ".repeat(2);
        long id = upload(pdf(line, line, line, line, line, line));
        // 부분 요약이 매번 길게 와서 합쳐도 300자를 넘는 경우 → 다시 줄이는 단계가 돌되, 끝없이 돌지는 않는다
        when(ai.summarizeSection(anyString(), anyInt(), anyInt())).thenReturn("x".repeat(250));
        when(ai.summarizeFinal(anyString(), eq(true))).thenReturn(RESULT);

        mockMvc.perform(post("/api/documents/{id}/summary", id))
                .andExpect(status().isOk());

        verify(ai, atLeast(1)).summarizeSection(anyString(), eq(0), eq(0)); // 부분 요약 다시 줄이기
        verify(ai, times(1)).summarizeFinal(anyString(), eq(true));
    }

    @Test
    void aiFailureIs503AndNothingIsSaved() throws Exception {
        long id = upload(pdf("Process and Thread"));
        when(ai.summarizeFinal(anyString(), anyBoolean())).thenThrow(new RuntimeException("503 high demand"));

        mockMvc.perform(post("/api/documents/{id}/summary", id))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("요약을 만들지 못했어요")));

        // 저장되지 않았으니 다음 요청은 AI를 다시 부른다
        // (이미 예외를 던지게 설정된 메서드는 when(...) 안에서 호출하면 그 자리에서 예외가 나므로 doReturn 형태로 바꾼다)
        doReturn(RESULT).when(ai).summarizeFinal(anyString(), anyBoolean());
        mockMvc.perform(post("/api/documents/{id}/summary", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cached").value(false));
    }

    @Test
    void failedDocumentCannotBeSummarized() throws Exception {
        long id = upload("%PDF-1.7 broken".getBytes()); // 추출 실패 → FAILED
        mockMvc.perform(post("/api/documents/{id}/summary", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("텍스트 추출이 끝난 문서만 요약할 수 있어요"));
    }

    @Test
    void unknownDocumentIs404() throws Exception {
        mockMvc.perform(post("/api/documents/{id}/summary", 999_999_999))
                .andExpect(status().isNotFound());
    }

    private long upload(byte[] pdf) throws Exception {
        String body = mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId)
                        .file(new MockMultipartFile("file", "doc.pdf", "application/pdf", pdf)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    private static byte[] pdf(String... pageTexts) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(font, 10);
                    cs.newLineAtOffset(40, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
