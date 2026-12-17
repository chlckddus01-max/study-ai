package com.studyai.backend.group;

import com.studyai.backend.chat.ChatHistoryService;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 그룹 삭제: 그룹 안의 모든 데이터(문서·원본·페이지·조각·요약·퀴즈·풀이·답·채팅·멤버)가 지워지고, 다른 그룹은 그대로인지.
 * 데이터는 실제 API로 만든다 (AI만 가짜)
 */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key", "app.demo.email=demo-delete@test.local"})
@AutoConfigureMockMvc
@Transactional
class GroupDeleteApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    GroupService groupService;

    @Autowired
    ChatHistoryService chatHistoryService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    EmbeddingModel embeddingModel;

    @MockitoBean
    SummaryAi summaryAi;

    @MockitoBean
    QuizAi quizAi;

    User alice; // 방장
    User bob;   // 멤버
    String aliceToken;
    Long groupId;
    long doomedDocument;
    long keptDocument; // 다른 그룹의 문서 (지워지면 안 됨)

    @BeforeEach
    void setUp() throws Exception {
        FakeEmbeddings.stub(embeddingModel);
        when(summaryAi.summarizeFinal(anyString(), anyBoolean()))
                .thenReturn(new SummaryAi.SummaryResult(List.of("요점"), List.of(new KeyConcept("프로세스", "설명"))));
        when(quizAi.generate(anyString(), anyInt(), anyInt(), any())).thenReturn(new QuizAi.QuizDraft(List.of(
                new QuizAi.DraftQuestion("문제", List.of("A", "B", "C", "D"), 0, "해설", 1, "힌트"))));

        alice = testUsers.create("alice");
        bob = testUsers.create("bob");
        aliceToken = testUsers.bearer(alice);
        GroupResponses.GroupDetail group = groupService.create(alice.getId(), "지울 그룹", null);
        groupId = group.id();
        groupService.join(bob.getId(), group.inviteCode());
        doomedDocument = fillDocument(groupId, alice);

        Long otherGroup = groupService.create(alice.getId(), "남길 그룹", null).id();
        keptDocument = fillDocument(otherGroup, alice);
    }

    @Test
    void deletesGroupAndEverythingInIt() throws Exception {
        Map<String, Integer> before = counts(doomedDocument);
        assertThat(before.values()).allMatch(n -> n > 0); // 모든 표에 실제로 데이터가 있는 상태에서 시작

        deleteGroup(aliceToken, groupId, "  지울 그룹 ").andExpect(status().isNoContent()); // 앞뒤 공백은 무시

        assertThat(counts(doomedDocument).values()).allMatch(n -> n == 0);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM study_groups WHERE id = ?", Integer.class, groupId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM group_members WHERE group_id = ?", Integer.class, groupId)).isZero();
        // 다른 그룹 데이터는 그대로
        assertThat(counts(keptDocument).values()).allMatch(n -> n > 0);
        // 멤버였던 bob의 그룹 목록에서도 사라진다
        mockMvc.perform(get("/api/groups/me").header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob)))
                .andExpect(jsonPath("$[?(@.id == " + groupId + ")]").isEmpty());
    }

    @Test
    void wrongNameOrNonOwnerCannotDelete() throws Exception {
        deleteGroup(aliceToken, groupId, "지울그룹")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("그룹 이름이 일치하지 않아요"));
        mockMvc.perform(delete("/api/groups/{g}", groupId).header(HttpHeaders.AUTHORIZATION, aliceToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        deleteGroup(testUsers.bearer(bob), groupId, "지울 그룹").andExpect(status().isForbidden());
        deleteGroup(testUsers.newBearer(), groupId, "지울 그룹").andExpect(status().isForbidden());

        assertThat(counts(doomedDocument).values()).allMatch(n -> n > 0);
    }

    @Test
    void demoAccountCannotDeleteDemoGroup() throws Exception {
        User demo = testUsers.save(User.create("demo-delete@test.local", "{test}x", "데모"));
        Long demoGroup = groupService.create(demo.getId(), "데모 그룹", null).id();

        deleteGroup(testUsers.bearer(demo), demoGroup, "데모 그룹")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(DemoGroupPolicy.MESSAGE));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM study_groups WHERE id = ?", Integer.class, demoGroup)).isOne();
    }

    /** 문서 업로드(→ 원본·페이지·조각) + 요약 + 퀴즈 + 힌트 + 풀이(→ 답) + 채팅 기록. 문서 id를 돌려준다 */
    private long fillDocument(Long group, User user) throws Exception {
        String token = testUsers.bearer(user);
        String body = mockMvc.perform(multipart("/api/groups/{g}/documents", group)
                        .file(new MockMultipartFile("file", "os.pdf", MediaType.APPLICATION_PDF_VALUE,
                                TestPdfs.pages("A process is a program in execution with its own address space.")))
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long doc = Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1"));

        mockMvc.perform(post("/api/documents/{id}/summary", doc).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());
        String quiz = mockMvc.perform(post("/api/documents/{id}/quizzes", doc).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"count\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long quizId = Long.parseLong(quiz.replaceAll("^\\{\"id\":(\\d+).*", "$1"));
        Long questionId = jdbc.queryForObject("SELECT id FROM quiz_questions WHERE quiz_id = ?", Long.class, quizId);
        mockMvc.perform(post("/api/quizzes/{q}/questions/{id}/hint", quizId, questionId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/quizzes/{id}/attempts", quizId).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[]}"))
                .andExpect(status().isCreated());
        chatHistoryService.saveQuestion(doc, user.getId(), "프로세스가 뭐야?");
        return doc;
    }

    /** 문서 하나에 딸린 표마다 행 수 */
    private Map<String, Integer> counts(long documentId) {
        Map<String, String> queries = new LinkedHashMap<>();
        queries.put("documents", "SELECT COUNT(*) FROM documents WHERE id = ?");
        queries.put("document_files", "SELECT COUNT(*) FROM document_files WHERE document_id = ?");
        queries.put("document_pages", "SELECT COUNT(*) FROM document_pages WHERE document_id = ?");
        queries.put("document_chunks", "SELECT COUNT(*) FROM document_chunks WHERE document_id = ?");
        queries.put("document_summaries", "SELECT COUNT(*) FROM document_summaries WHERE document_id = ?");
        queries.put("quizzes", "SELECT COUNT(*) FROM quizzes WHERE document_id = ?");
        queries.put("quiz_questions", "SELECT COUNT(*) FROM quiz_questions q JOIN quizzes z ON z.id = q.quiz_id WHERE z.document_id = ?");
        queries.put("quiz_attempts", "SELECT COUNT(*) FROM quiz_attempts a JOIN quizzes z ON z.id = a.quiz_id WHERE z.document_id = ?");
        queries.put("quiz_answers", """
                SELECT COUNT(*) FROM quiz_answers qa JOIN quiz_attempts a ON a.id = qa.attempt_id
                JOIN quizzes z ON z.id = a.quiz_id WHERE z.document_id = ?""");
        queries.put("quiz_hint_requests", """
                SELECT COUNT(*) FROM quiz_hint_requests h JOIN quiz_questions q ON q.id = h.question_id
                JOIN quizzes z ON z.id = q.quiz_id WHERE z.document_id = ?""");
        queries.put("chat_messages", "SELECT COUNT(*) FROM chat_messages WHERE document_id = ?");
        Map<String, Integer> result = new LinkedHashMap<>();
        queries.forEach((table, sql) -> result.put(table, jdbc.queryForObject(sql, Integer.class, documentId)));
        return result;
    }

    private ResultActions deleteGroup(String token, Long group, String name) throws Exception {
        return mockMvc.perform(delete("/api/groups/{g}", group).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"));
    }
}
