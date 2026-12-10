package com.studyai.backend.quiz;

import com.studyai.backend.rag.FakeEmbeddings;
import com.studyai.backend.support.TestPdfs;
import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 퀴즈 생성: AI 응답 검사, 형식이 틀리면 한 번 다시 요청, 그래도 틀리면 503. AI는 가짜 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class QuizCreateApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    EmbeddingModel embeddingModel;

    @MockitoBean
    QuizAi quizAi;

    String a;
    long documentId;

    @BeforeEach
    void setUp() throws Exception {
        FakeEmbeddings.stub(embeddingModel);
        User alice = testUsers.create("alice");
        a = testUsers.bearer(alice);
        Long groupId = testUsers.groupOwnedBy(alice);
        // 3쪽짜리 PDF 업로드 → 테스트 설정에서는 임베딩까지 바로 끝나 DONE이 된다
        String body = mockMvc.perform(multipart("/api/groups/{g}/documents", groupId)
                        .file(new MockMultipartFile("file", "os.pdf", MediaType.APPLICATION_PDF_VALUE, TestPdfs.pages(
                                "A process is a program in execution with its own address space and a PCB.",
                                "Threads in the same process share code, data and heap but have their own stacks.",
                                "Context switching between threads is cheaper because the address space stays the same.")))
                        .header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        documentId = Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1"));
    }

    @Test
    void createsQuizWithQuestionsWithinPageRange() throws Exception {
        when(quizAi.generate(anyString(), eq(5), eq(3), isNull())).thenReturn(QuizDrafts.valid(5));

        create("{\"count\":5}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.questionCount").value(5))
                .andExpect(jsonPath("$.documentName").value("os.pdf"))
                .andExpect(jsonPath("$.createdByNickname").value("alice"))
                .andExpect(jsonPath("$.myBestScore").doesNotExist());

        List<Integer> pages = jdbc.queryForList("""
                SELECT q.source_page FROM quiz_questions q JOIN quizzes z ON z.id = q.quiz_id
                WHERE z.document_id = ? ORDER BY q.order_no""", Integer.class, documentId);
        assertThat(pages).hasSize(5).allMatch(p -> p >= 1 && p <= 3);
        verify(quizAi, times(1)).generate(anyString(), anyInt(), anyInt(), isNull());
    }

    @Test
    void retriesOnceWithFeedbackWhenFormatIsWrong() throws Exception {
        QuizAi.QuizDraft broken = new QuizAi.QuizDraft(List.of(
                QuizDrafts.question(0, List.of("a", "b", "c"), 0, 1)));
        when(quizAi.generate(anyString(), eq(1), eq(3), isNull())).thenReturn(broken);
        when(quizAi.generate(anyString(), eq(1), eq(3), eq("- 1번 문제: 보기가 정확히 4개여야 한다")))
                .thenReturn(QuizDrafts.valid(1));

        create("{\"count\":1}").andExpect(status().isCreated());
    }

    @Test
    void failsWith503AfterTwoBadResponses() throws Exception {
        when(quizAi.generate(anyString(), anyInt(), anyInt(), any())).thenThrow(new RuntimeException("not json"));

        create("{\"count\":5}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("퀴즈를 만들지 못했어요. 잠시 후 다시 시도해 주세요."));
        verify(quizAi, times(2)).generate(anyString(), anyInt(), anyInt(), any());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quizzes WHERE document_id = ?", Long.class, documentId))
                .isZero();
    }

    @Test
    void defaultsToFiveAndRejectsMoreThanTen() throws Exception {
        when(quizAi.generate(anyString(), eq(5), anyInt(), isNull())).thenReturn(QuizDrafts.valid(5));
        create("").andExpect(status().isCreated()).andExpect(jsonPath("$.questionCount").value(5));

        create("{\"count\":11}").andExpect(status().isBadRequest());
    }

    @Test
    void outsiderGets403WithoutCallingAi() throws Exception {
        mockMvc.perform(post("/api/documents/{id}/quizzes", documentId)
                        .header(HttpHeaders.AUTHORIZATION, testUsers.newBearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"count\":5}"))
                .andExpect(status().isForbidden());
        verify(quizAi, never()).generate(anyString(), anyInt(), anyInt(), any());
    }

    private ResultActions create(String json) throws Exception {
        var req = post("/api/documents/{id}/quizzes", documentId).header(HttpHeaders.AUTHORIZATION, a);
        if (!json.isEmpty()) req.contentType(MediaType.APPLICATION_JSON).content(json);
        return mockMvc.perform(req);
    }

    private static String any() {
        return org.mockito.ArgumentMatchers.any();
    }
}
