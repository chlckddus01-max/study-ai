package com.studyai.backend.document;

import com.studyai.backend.chat.RagChatAi;
import com.studyai.backend.group.GroupAccess;
import com.studyai.backend.rag.FakeEmbeddings;
import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 완료 기준 1~3을 API로 확인: A가 그룹에 올린 문서를
 * B(초대 코드로 참여)는 보고 질문할 수 있고, C(미참여)는 모든 문서 API에서 403.
 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class DocumentAccessApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    EmbeddingModel embeddingModel;

    @MockitoBean
    RagChatAi chatAi;

    String a;
    String b;
    String c;
    Long groupId;
    long documentId;

    @BeforeEach
    void setUp() throws Exception {
        FakeEmbeddings.stub(embeddingModel);
        when(chatAi.answer(anyString(), any())).thenReturn(Flux.just("스레드는 실행 단위예요 (1쪽)"));

        User alice = testUsers.create("alice");
        a = testUsers.bearer(alice);
        b = testUsers.newBearer();
        c = testUsers.newBearer();

        // A: 그룹 생성 → PDF 업로드
        groupId = testUsers.groupOwnedBy(alice);
        String body = mockMvc.perform(multipart("/api/groups/{g}/documents", groupId)
                        .file(new MockMultipartFile("file", "os.pdf", MediaType.APPLICATION_PDF_VALUE, pdf("Process and Thread")))
                        .header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        documentId = Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1"));

        // B: 초대 코드로 참여
        String code = jdbc.queryForObject("SELECT invite_code FROM study_groups WHERE id = ?", String.class, groupId);
        mockMvc.perform(post("/api/groups/join").header(HttpHeaders.AUTHORIZATION, b)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void joinedMemberCanReadAndAsk() throws Exception {
        mockMvc.perform(get("/api/groups/{g}/documents", groupId).header(HttpHeaders.AUTHORIZATION, b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(documentId))
                .andExpect(jsonPath("$[0].uploaderNickname").value("alice"));
        mockMvc.perform(get("/api/documents/{id}", documentId).header(HttpHeaders.AUTHORIZATION, b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("os.pdf"))
                .andExpect(jsonPath("$.groupName").value("alice의 그룹"));
        mockMvc.perform(get("/api/documents/{id}/file", documentId).header(HttpHeaders.AUTHORIZATION, b))
                .andExpect(status().isOk());
        // 질문: SSE 스트림이 시작된다
        mockMvc.perform(chat(b)).andExpect(request().asyncStarted());
    }

    @Test
    void outsiderGets403FromEveryDocumentApi() throws Exception {
        expect403(mockMvc.perform(get("/api/documents/{id}", documentId).header(HttpHeaders.AUTHORIZATION, c)));
        expect403(mockMvc.perform(get("/api/documents/{id}/file", documentId).header(HttpHeaders.AUTHORIZATION, c)));
        expect403(mockMvc.perform(chat(c))); // 스트림이 아니라 일반 403 JSON
        expect403(mockMvc.perform(post("/api/documents/{id}/summary", documentId).header(HttpHeaders.AUTHORIZATION, c)));
        expect403(mockMvc.perform(post("/api/documents/{id}/embeddings", documentId).header(HttpHeaders.AUTHORIZATION, c)));
        expect403(mockMvc.perform(get("/api/groups/{g}/documents", groupId).header(HttpHeaders.AUTHORIZATION, c)));
        expect403(mockMvc.perform(multipart("/api/groups/{g}/documents", groupId)
                .file(new MockMultipartFile("file", "x.pdf", MediaType.APPLICATION_PDF_VALUE, pdf("x")))
                .header(HttpHeaders.AUTHORIZATION, c)));
    }

    @Test
    void unknownDocumentIs404ForEveryone() throws Exception {
        mockMvc.perform(get("/api/documents/{id}", 999_999_999).header(HttpHeaders.AUTHORIZATION, c))
                .andExpect(status().isNotFound());
    }

    private org.springframework.test.web.servlet.RequestBuilder chat(String token) {
        return post("/api/documents/{id}/chat", documentId)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                .content("{\"question\":\"스레드란?\"}");
    }

    private static void expect403(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(GroupAccess.NOT_MEMBER_MESSAGE));
    }

    private static byte[] pdf(String text) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 14);
                cs.newLineAtOffset(72, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
