package com.studyai.backend.stats;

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
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 오답 노트와 이번 주 요약 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class MyStatsApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    StatsFixture fixture;

    @Autowired
    JdbcTemplate jdbc;

    User alice;
    String a;
    Long groupId;
    StatsFixture.QuizIds quiz; // 3문제, 정답: 0, 1, 2번 보기 / 근거 1, 2, 3쪽

    @BeforeEach
    void setUp() {
        alice = testUsers.create("alice");
        a = testUsers.bearer(alice);
        groupId = testUsers.groupOwnedBy(alice);
        quiz = fixture.quiz(fixture.document("os.pdf", alice.getId(), groupId), alice.getId(), 3);
    }

    @Test
    void wrongAnswersShowLatestWrongTryOncePerQuestion() throws Exception {
        submit(quiz, 0, 3, null); // 2번 틀림(3), 3번 안 고름
        submit(quiz, 0, 2, 2);    // 2번 또 틀림(2), 3번은 맞힘

        mockMvc.perform(get("/api/me/wrong-answers").header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                // 가장 최근에 틀린 것이 먼저: 2번 문제(두 번째 제출에서 2를 고름)
                .andExpect(jsonPath("$[0].question").value("문제 2"))
                .andExpect(jsonPath("$[0].selectedIndex").value(2))
                .andExpect(jsonPath("$[0].answerIndex").value(1))
                .andExpect(jsonPath("$[0].options", hasSize(4)))
                .andExpect(jsonPath("$[0].options[1]").value("나"))
                .andExpect(jsonPath("$[0].explanation").value("해설 2"))
                .andExpect(jsonPath("$[0].sourcePage").value(2))
                .andExpect(jsonPath("$[0].documentName").value("os.pdf"))
                .andExpect(jsonPath("$[0].groupName").value("alice의 그룹"))
                // 3번 문제는 첫 제출에서 답하지 않아 오답 (나중에 맞혔어도 틀렸던 기록은 남는다)
                .andExpect(jsonPath("$[1].question").value("문제 3"))
                .andExpect(jsonPath("$[1].selectedIndex").doesNotExist());
    }

    @Test
    void wrongAnswersCanBeFilteredByGroup() throws Exception {
        Long otherGroup = testUsers.groupOwnedBy(alice);
        StatsFixture.QuizIds other = fixture.quiz(fixture.document("net.pdf", alice.getId(), otherGroup), alice.getId(), 1);
        submit(quiz, 1, 1, 2);   // 1번 틀림
        submit(other, 3);        // 다른 그룹 1번 틀림

        mockMvc.perform(get("/api/me/wrong-answers").header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/api/me/wrong-answers").param("groupId", groupId.toString()).header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].documentName").value("os.pdf"));
        mockMvc.perform(get("/api/me/wrong-answers").param("groupId", groupId.toString())
                        .header(HttpHeaders.AUTHORIZATION, testUsers.newBearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void weeklySummaryCountsOnlyThisWeek() throws Exception {
        submit(quiz, 0, 1, 2);   // 100%, 오답 0
        submit(quiz, 0, 0, 0);   // 33%, 오답 2
        Long doc = jdbc.queryForObject("SELECT document_id FROM quizzes WHERE id = ?", Long.class, quiz.quizId());
        fixture.ask(doc, alice.getId(), "질문 하나");
        // 한 달 전 제출은 이번 주에서 빠진다
        submit(quiz, 3, 3, 3);
        jdbc.update("UPDATE quiz_attempts SET submitted_at = now() - interval '30 days' WHERE user_id = ? AND score = 0",
                alice.getId());

        mockMvc.perform(get("/api/me/weekly").header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").exists())
                .andExpect(jsonPath("$.quizCount").value(1))
                .andExpect(jsonPath("$.attemptCount").value(2))
                .andExpect(jsonPath("$.averageScore").value(67)) // (100 + 33.3) / 2 = 66.7
                .andExpect(jsonPath("$.wrongCount").value(2))
                .andExpect(jsonPath("$.questionCount").value(1));
    }

    @Test
    void newUserHasEmptyWeekAndNoWrongAnswers() throws Exception {
        String fresh = testUsers.newBearer();
        mockMvc.perform(get("/api/me/weekly").header(HttpHeaders.AUTHORIZATION, fresh))
                .andExpect(jsonPath("$.attemptCount").value(0))
                .andExpect(jsonPath("$.averageScore").doesNotExist())
                .andExpect(jsonPath("$.wrongCount").value(0));
        mockMvc.perform(get("/api/me/wrong-answers").header(HttpHeaders.AUTHORIZATION, fresh))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    /** 문제 순서대로 고른 보기 (null = 안 고름) */
    private void submit(StatsFixture.QuizIds q, Integer... selected) throws Exception {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < selected.length; i++) {
            items.add("{\"questionId\":" + q.questionIds().get(i) + ",\"selectedIndex\":" + selected[i] + "}");
        }
        mockMvc.perform(post("/api/quizzes/{id}/attempts", q.quizId()).header(HttpHeaders.AUTHORIZATION, a)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[" + String.join(",", items) + "]}"))
                .andExpect(status().isCreated());
    }
}
