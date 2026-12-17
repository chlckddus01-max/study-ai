package com.studyai.backend.ai;

import com.studyai.backend.quiz.QuizAi;
import com.studyai.backend.rag.FakeEmbeddings;
import com.studyai.backend.summary.KeyConcept;
import com.studyai.backend.summary.SummaryAi;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 요약·퀴즈를 만들 때 AI 비용이 저장되고, 재사용할 때 아낀 호출·토큰이 관리자 API에 집계되는지.
 * AI는 가짜지만, 진짜처럼 응답마다 AiUsage.record(토큰 사용량)를 부르게 했다.
 */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key", "app.admin-emails=usage-admin@test.local"})
@AutoConfigureMockMvc
@Transactional
class AiUsageApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    AiUsageQueryRepository usage;

    @MockitoBean
    EmbeddingModel embeddingModel;

    @MockitoBean
    SummaryAi summaryAi;

    @MockitoBean
    QuizAi quizAi;

    String member;
    String admin;
    long documentId;

    @BeforeEach
    void setUp() throws Exception {
        FakeEmbeddings.stub(embeddingModel);
        User alice = testUsers.create("alice");
        member = testUsers.bearer(alice);
        admin = testUsers.bearer(testUsers.save(User.create("usage-admin@test.local", "{test}x", "관리자")));
        Long groupId = testUsers.groupOwnedBy(alice);
        String body = mockMvc.perform(multipart("/api/groups/{g}/documents", groupId)
                        .file(new MockMultipartFile("file", "os.pdf", MediaType.APPLICATION_PDF_VALUE, TestPdfs.pages(
                                "A process is a program in execution with its own address space and a PCB.",
                                "Threads in the same process share code, data and heap but have their own stacks.")))
                        .header(HttpHeaders.AUTHORIZATION, member))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        documentId = Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1"));
    }

    @Test
    void reportsGenerationCostAndSavingsFromReuse() throws Exception {
        AiUsageReport.Feature summaryBefore = usage.summaryUsage();
        AiUsageReport.Feature quizBefore = usage.quizUsage();
        // 요약: 한 번에 만들어짐 (AI 1번, 1000+200 토큰)
        when(summaryAi.summarizeFinal(anyString(), anyBoolean())).thenAnswer(inv -> {
            AiUsage.record(AiUsageTest.response(1000, 200));
            return new SummaryAi.SummaryResult(List.of("요점"), List.of(new KeyConcept("프로세스", "실행 중인 프로그램")));
        });
        // 퀴즈: 첫 응답은 형식이 틀리고(보기 3개) 두 번째에 성공 → AI 2번, 각 3000+500 토큰
        when(quizAi.generate(anyString(), anyInt(), anyInt(), any())).thenAnswer(inv -> {
            AiUsage.record(AiUsageTest.response(3000, 500));
            return draft(inv.getArgument(3) == null ? 3 : 4);
        });

        for (int i = 0; i < 3; i++) { // 처음 1번은 생성, 2번은 저장된 요약
            mockMvc.perform(post("/api/documents/{id}/summary", documentId).header(HttpHeaders.AUTHORIZATION, member))
                    .andExpect(status().isOk());
        }
        String quiz = mockMvc.perform(post("/api/documents/{id}/quizzes", documentId)
                        .header(HttpHeaders.AUTHORIZATION, member)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"count\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long quizId = Long.parseLong(quiz.replaceAll("^\\{\"id\":(\\d+).*", "$1"));
        for (int i = 0; i < 3; i++) { // 3번 풀기 → 첫 풀이를 뺀 2번이 재사용
            mockMvc.perform(post("/api/quizzes/{id}/attempts", quizId).header(HttpHeaders.AUTHORIZATION, member)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[]}"))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/admin/ai-usage").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.savedCalls").isNumber())
                .andExpect(jsonPath("$.quiz.savedTokens").isNumber());

        // 로컬 DB에는 개발하며 만든 요약·퀴즈가 있으므로, 이 테스트 전후의 차이로 확인한다
        AiUsageReport.Feature summaryDiff = minus(usage.summaryUsage(), summaryBefore);
        assertThat(summaryDiff).isEqualTo(new AiUsageReport.Feature(1, 1, 1, 1000, 200, null, 2, 2, 2400));
        AiUsageReport.Feature quizDiff = minus(usage.quizUsage(), quizBefore);
        assertThat(quizDiff).isEqualTo(new AiUsageReport.Feature(1, 1, 2, 6000, 1000, null, 2, 4, 14000));
    }

    @Test
    void onlyAdminCanSeeUsage() throws Exception {
        mockMvc.perform(get("/api/admin/ai-usage").header(HttpHeaders.AUTHORIZATION, member))
                .andExpect(status().isForbidden());
    }

    /** 두 집계의 차이 (평균 시간은 비교하지 않으므로 null) */
    private static AiUsageReport.Feature minus(AiUsageReport.Feature a, AiUsageReport.Feature b) {
        return new AiUsageReport.Feature(a.generated() - b.generated(), a.measured() - b.measured(),
                a.aiCalls() - b.aiCalls(), a.inputTokens() - b.inputTokens(), a.outputTokens() - b.outputTokens(),
                null, a.reused() - b.reused(), a.savedCalls() - b.savedCalls(), a.savedTokens() - b.savedTokens());
    }

    /** 문제 1개짜리 응답. 보기 수를 3으로 주면 검사에 걸린다 */
    private static QuizAi.QuizDraft draft(int optionCount) {
        List<String> options = new ArrayList<>(List.of("A", "B", "C", "D").subList(0, optionCount));
        return new QuizAi.QuizDraft(List.of(new QuizAi.DraftQuestion("문제", options, 0, "해설", 1, "힌트")));
    }
}
