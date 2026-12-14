package com.studyai.backend.quiz;

import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.group.GroupResponses;
import com.studyai.backend.group.GroupService;
import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 퀴즈 풀기: 제출 전에는 정답이 없고, 제출하면 채점·해설·근거 페이지. 다시 풀면 목록에 최고 점수 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class QuizPlayApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    GroupService groupService;

    @Autowired
    DocumentRepository documentRepository;

    @Autowired
    QuizRepository quizRepository;

    @Autowired
    QuizQuestionRepository questionRepository;

    @Autowired
    JdbcTemplate jdbc;

    String a;
    String b;
    Long groupId;
    Long documentId;
    Long quizId;
    List<Long> questionIds = new ArrayList<>(); // 정답: 0번 문제 → 보기 0, 1번 → 1, 2번 → 2

    @BeforeEach
    void setUp() {
        User alice = testUsers.create("alice");
        User bob = testUsers.create("bob");
        a = testUsers.bearer(alice);
        b = testUsers.bearer(bob);
        GroupResponses.GroupDetail group = groupService.create(alice.getId(), "운영체제", null);
        groupService.join(bob.getId(), group.inviteCode());
        groupId = group.id();
        documentId = documentRepository.save(Document.uploaded("os.pdf", alice.getId(), groupId)).getId();

        Quiz quiz = quizRepository.save(new Quiz(documentId, alice.getId(), 3, null));
        quizId = quiz.getId();
        for (int i = 0; i < 3; i++) {
            questionIds.add(questionRepository.save(new QuizQuestion(quiz, i + 1, "문제 " + (i + 1),
                    List.of("가", "나", "다", "라"), i, "해설 " + (i + 1), i + 2)).getId());
        }
    }

    @Test
    void viewHasNoAnswersBeforeSubmitting() throws Exception {
        String body = mockMvc.perform(get("/api/quizzes/{id}", quizId).header(HttpHeaders.AUTHORIZATION, b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentName").value("os.pdf"))
                .andExpect(jsonPath("$.questions", hasSize(3)))
                .andExpect(jsonPath("$.questions[0].options", hasSize(4)))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("answerIndex", "explanation", "sourcePage", "해설");
    }

    @Test
    void submitGradesAndRevealsExplanations() throws Exception {
        // 1번 맞힘, 2번 틀림, 3번 안 고름
        submit(a, answers(0, 3, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(1))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.results[0].correct").value(true))
                .andExpect(jsonPath("$.results[1].correct").value(false))
                .andExpect(jsonPath("$.results[1].selectedIndex").value(3))
                .andExpect(jsonPath("$.results[1].answerIndex").value(1))
                .andExpect(jsonPath("$.results[1].explanation").value("해설 2"))
                .andExpect(jsonPath("$.results[1].sourcePage").value(3))
                .andExpect(jsonPath("$.results[2].selectedIndex").doesNotExist())
                .andExpect(jsonPath("$.results[2].correct").value(false));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM quiz_answers qa JOIN quiz_attempts t ON t.id = qa.attempt_id
                WHERE t.quiz_id = ? AND qa.correct = false""", Long.class, quizId)).isEqualTo(2);
    }

    @Test
    void retakingKeepsBestScorePerUser() throws Exception {
        submit(a, answers(0, 0, 0)).andExpect(jsonPath("$.score").value(1));
        submit(a, answers(0, 1, 2)).andExpect(jsonPath("$.score").value(3));
        submit(a, answers(3, 3, 3)).andExpect(jsonPath("$.score").value(0));

        mockMvc.perform(get("/api/documents/{id}/quizzes", documentId).header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].myBestScore").value(3))
                .andExpect(jsonPath("$[0].myAttemptCount").value(3))
                .andExpect(jsonPath("$[0].createdByNickname").value("alice"));
        // B는 아직 안 풀었다
        mockMvc.perform(get("/api/groups/{g}/quizzes", groupId).header(HttpHeaders.AUTHORIZATION, b))
                .andExpect(jsonPath("$[0].documentName").value("os.pdf"))
                .andExpect(jsonPath("$[0].myBestScore").doesNotExist())
                .andExpect(jsonPath("$[0].myAttemptCount").value(0));
    }

    @Test
    void rejectsForeignDuplicateOrOutOfRangeAnswers() throws Exception {
        submit(a, "{\"answers\":[{\"questionId\":999999,\"selectedIndex\":0}]}").andExpect(status().isBadRequest());
        submit(a, "{\"answers\":[{\"questionId\":" + questionIds.get(0) + ",\"selectedIndex\":0},"
                + "{\"questionId\":" + questionIds.get(0) + ",\"selectedIndex\":1}]}").andExpect(status().isBadRequest());
        submit(a, "{\"answers\":[{\"questionId\":" + questionIds.get(0) + ",\"selectedIndex\":4}]}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void outsiderGets403AndUnknownQuizIs404() throws Exception {
        String c = testUsers.newBearer();
        mockMvc.perform(get("/api/quizzes/{id}", quizId).header(HttpHeaders.AUTHORIZATION, c)).andExpect(status().isForbidden());
        submit(c, answers(0, 1, 2)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/documents/{id}/quizzes", documentId).header(HttpHeaders.AUTHORIZATION, c))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/groups/{g}/quizzes", groupId).header(HttpHeaders.AUTHORIZATION, c))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/quizzes/{id}", 999999).header(HttpHeaders.AUTHORIZATION, a)).andExpect(status().isNotFound());
    }

    /** 문제 순서대로 고른 보기 (null = 안 고름) */
    private String answers(Integer... selected) {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < selected.length; i++) {
            items.add("{\"questionId\":" + questionIds.get(i) + ",\"selectedIndex\":" + selected[i] + "}");
        }
        return "{\"answers\":[" + String.join(",", items) + "]}";
    }

    private ResultActions submit(String bearer, String json) throws Exception {
        return mockMvc.perform(post("/api/quizzes/{id}/attempts", quizId).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
