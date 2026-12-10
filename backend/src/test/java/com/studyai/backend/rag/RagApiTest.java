package com.studyai.backend.rag;

import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
import org.springframework.web.context.WebApplicationContext;

import com.studyai.backend.chat.RagChatAi;
import com.studyai.backend.rag.DocumentChunkRepository.ScoredChunk;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 업로드 → 청킹·임베딩 → pgvector 저장 → 질문 → 검색 → 출처까지, 실제 PostgreSQL(Docker)로 검증한다.
 * AI 두 곳(임베딩 모델, 답변 LLM)만 가짜로 바꾼다. 임베딩은 "같은 단어가 많을수록 비슷한" 가짜 벡터(FakeEmbeddings).
 */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key", "app.rag.embedding-max-retries=0",
        "app.admin-emails=rag-admin@test.local"})
@AutoConfigureMockMvc
@Transactional
class RagApiTest {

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
    DocumentChunkRepository chunkRepository;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    EmbeddingModel embeddingModel;

    @MockitoBean
    RagChatAi chatAi;

    @BeforeEach
    void setUp() {
        FakeEmbeddings.stub(embeddingModel);
    }

    @Test
    void uploadStoresChunksWithPageNumbersAndIsDoneOnlyAfterEmbedding() throws Exception {
        long id = upload("os.pdf", "Process and Thread basics", null, "Context switching saves registers");

        List<Integer> pages = jdbc.queryForList(
                "SELECT page_number FROM document_chunks WHERE document_id = ? ORDER BY chunk_index", Integer.class, id);
        assertThat(pages).containsExactly(1, 3); // 빈 2쪽은 조각이 없다
        assertThat(jdbc.queryForObject(
                "SELECT vector_dims(embedding) FROM document_chunks WHERE document_id = ? LIMIT 1", Integer.class, id))
                .isEqualTo(768);
    }

    @Test
    void searchFindsMostSimilarChunkOnlyInsideTheSameDocument() throws Exception {
        long os = upload("os.pdf", "Process and Thread basics", "Memory paging and segmentation",
                "Context switching saves registers");
        // 다른 문서에 질문과 더 똑같은 문장이 있어도 검색되면 안 된다
        long other = upload("other.pdf", "What is context switching exactly context switching");

        List<ScoredChunk> found = chunkRepository.findMostSimilar(os, FakeEmbeddings.vectorOf("what is context switching"), 5);

        assertThat(found).extracting(ScoredChunk::pageNumber).first().isEqualTo(3);
        assertThat(found).extracting(ScoredChunk::content).noneMatch(c -> c.contains("exactly"));
        assertThat(found).hasSize(3); // os 문서의 조각 3개만
        assertThat(found.get(0).similarity()).isGreaterThan(found.get(1).similarity());
        assertThat(other).isNotEqualTo(os);
    }

    @Test
    void chatAnswersFromRetrievedChunksAndSendsCitedPagesAsSources() throws Exception {
        long id = upload("os.pdf", "Process and Thread basics", "Memory paging and segmentation",
                "Context switching saves registers");
        when(chatAi.answer(anyString(), anyList()))
                .thenReturn(Flux.just("문맥 교환은 레지스터를 저장하는 과정이에요 ", "(3쪽)."));

        String body = chat(id, "What is context switching?");

        assertThat(body).containsSubsequence(
                "event:token", "event:token", "event:done", "data: {\"sources\":[3]}");

        // LLM에는 검색된 조각이 비슷한 순서로 전달된다 (3쪽이 맨 앞)
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ScoredChunk>> chunks = ArgumentCaptor.forClass(List.class);
        verify(chatAi).answer(eq("What is context switching?"), chunks.capture());
        assertThat(chunks.getValue().getFirst().pageNumber()).isEqualTo(3);
    }

    @Test
    void notFoundAnswerHasNoSources() throws Exception {
        long id = upload("os.pdf", "Process and Thread basics");
        when(chatAi.answer(anyString(), anyList())).thenReturn(Flux.just(RagChatAi.NOT_FOUND));

        assertThat(chat(id, "오늘 점심 메뉴는?")).contains("data: {\"sources\":[]}");
    }

    @Test
    void embeddingFailureMarksFailedAndRetryMakesItDone() throws Exception {
        reset(embeddingModel);
        when(embeddingModel.embed(anyList())).thenThrow(new IllegalStateException("API 키 오류"));

        String body = mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile("os.pdf", pdf("Process and Thread"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("질문 준비(임베딩)에 실패했어요. 다시 시도해 주세요"))
                .andExpect(jsonPath("$.pageCount").value(1)) // 텍스트 추출은 성공했으므로 페이지 수는 있다
                .andReturn().getResponse().getContentAsString();
        long id = idOf(body);

        // "다시 시도": 페이지 텍스트로 임베딩만 다시
        FakeEmbeddings.stub(embeddingModel);
        mockMvc.perform(post("/api/documents/{id}/embeddings", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.errorMessage").doesNotExist());
        assertThat(chunkRepository.countByDocumentId(id)).isEqualTo(1);
    }

    @Test
    void backfillEmbedsDocumentsUploadedBeforeRag() throws Exception {
        long id = upload("old.pdf", "Process and Thread basics");
        jdbc.update("DELETE FROM document_chunks WHERE document_id = ?", id); // RAG 이전 문서 흉내

        // 조각이 없으면 채팅은 이유를 알려 주는 error 이벤트
        assertThat(chat(id, "프로세스란?")).contains("event:error", "질문 준비(임베딩)가 안 됐어요");
        verify(chatAi, never()).answer(anyString(), any());

        // backfill은 관리자만
        String admin = testUsers.bearer(testUsers.save(
                com.studyai.backend.user.User.create("rag-admin@test.local", "{test}x", "관리자")));
        mockMvc.perform(post("/api/admin/embeddings/backfill").header(org.springframework.http.HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queued[?(@ == " + id + ")]").exists());
        assertThat(chunkRepository.countByDocumentId(id)).isEqualTo(1);
    }

    @Test
    void reindexOfUnknownDocumentIs404() throws Exception {
        mockMvc.perform(post("/api/documents/{id}/embeddings", 999_999_999))
                .andExpect(status().isNotFound());
    }

    private long upload(String name, String... pageTexts) throws Exception {
        String body = mockMvc.perform(multipart("/api/groups/{groupId}/documents", groupId).file(pdfFile(name, pdf(pageTexts))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andReturn().getResponse().getContentAsString();
        return idOf(body);
    }

    private String chat(long id, String question) throws Exception {
        MvcResult started = mockMvc.perform(post("/api/documents/{id}/chat", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{\"question\":\"" + question + "\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        return mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static long idOf(String body) {
        return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    private static MockMultipartFile pdfFile(String name, byte[] content) {
        return new MockMultipartFile("file", name, "application/pdf", content);
    }

    /** 페이지마다 한 줄씩 글을 쓴 PDF. null이면 빈 페이지 */
    static byte[] pdf(String... pageTexts) throws IOException {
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
