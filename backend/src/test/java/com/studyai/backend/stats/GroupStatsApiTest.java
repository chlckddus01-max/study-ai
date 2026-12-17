package com.studyai.backend.stats;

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
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 그룹 학습 현황: 멤버별 푼 퀴즈 수·평균 점수·질문 수·마지막 활동, 최근 7일 값. 다른 그룹 활동은 세지 않는다 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class GroupStatsApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    GroupService groupService;

    @Autowired
    StatsFixture fixture;

    @Autowired
    JdbcTemplate jdbc;

    User alice;
    User bob;
    Long groupId;
    StatsFixture.QuizIds quiz; // 4문제, 정답: 0, 1, 2, 3번 보기

    @BeforeEach
    void setUp() {
        alice = testUsers.create("alice");
        bob = testUsers.create("bob");
        GroupResponses.GroupDetail group = groupService.create(alice.getId(), "운영체제", null);
        groupService.join(bob.getId(), group.inviteCode());
        groupId = group.id();
        Long doc = fixture.document("os.pdf", alice.getId(), groupId);
        quiz = fixture.quiz(doc, alice.getId(), 4);
        fixture.ask(doc, bob.getId(), "스레드가 뭐야?");
        fixture.ask(doc, bob.getId(), "PCB에는 뭐가 있어?");
    }

    @Test
    void countsEachMembersActivity() throws Exception {
        submit(alice, 0, 1, 2, 3); // 100%
        submit(alice, 0, 0, 0, 0); // 25%
        submit(bob, 0, 1, 0, 0);   // 50%

        mockMvc.perform(get("/api/groups/{g}/stats", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members", hasSize(2)))
                .andExpect(jsonPath("$.members[0].nickname").value("alice"))
                .andExpect(jsonPath("$.members[0].role").value("OWNER"))
                .andExpect(jsonPath("$.members[0].me").value(false))
                .andExpect(jsonPath("$.members[0].total.quizCount").value(1))     // 같은 퀴즈 두 번 → 1개
                .andExpect(jsonPath("$.members[0].total.attemptCount").value(2))
                .andExpect(jsonPath("$.members[0].total.averageScore").value(63)) // (100 + 25) / 2 = 62.5 → 63
                .andExpect(jsonPath("$.members[0].total.questionCount").value(0))
                .andExpect(jsonPath("$.members[0].lastActivityAt").exists())
                .andExpect(jsonPath("$.members[1].me").value(true))
                .andExpect(jsonPath("$.members[1].total.averageScore").value(50))
                .andExpect(jsonPath("$.members[1].total.questionCount").value(2));
    }

    @Test
    void recentSevenDaysExcludeOlderActivity() throws Exception {
        submit(alice, 0, 1, 2, 3);
        submit(alice, 3, 3, 3, 3); // 25%, 이 제출만 최근
        jdbc.update("UPDATE quiz_attempts SET submitted_at = now() - interval '10 days' WHERE user_id = ? AND score = 4",
                alice.getId());

        mockMvc.perform(get("/api/groups/{g}/stats", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(alice)))
                .andExpect(jsonPath("$.members[0].total.attemptCount").value(2))
                .andExpect(jsonPath("$.members[0].total.averageScore").value(63))
                .andExpect(jsonPath("$.members[0].recent.attemptCount").value(1))
                .andExpect(jsonPath("$.members[0].recent.averageScore").value(25));
    }

    @Test
    void memberWhoLeftIsNotCountedButTheirRecordsStay() throws Exception {
        submit(bob, 0, 1, 0, 0);
        mockMvc.perform(delete("/api/groups/{g}/members/me", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/groups/{g}/stats", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members", hasSize(1)))
                .andExpect(jsonPath("$.members[0].nickname").value("alice"));
        // 나간 사람의 풀이·질문 기록은 지우지 않는다
        Integer attempts = jdbc.queryForObject("SELECT COUNT(*) FROM quiz_attempts WHERE user_id = ?", Integer.class, bob.getId());
        Integer questions = jdbc.queryForObject("SELECT COUNT(*) FROM chat_messages WHERE user_id = ?", Integer.class, bob.getId());
        assertThat(attempts).isEqualTo(1);
        assertThat(questions).isEqualTo(2);
    }

    @Test
    void memberWithoutActivityHasZerosAndNulls() throws Exception {
        mockMvc.perform(get("/api/groups/{g}/stats", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(alice)))
                .andExpect(jsonPath("$.members[0].me").value(true))
                .andExpect(jsonPath("$.members[0].total.quizCount").value(0))
                .andExpect(jsonPath("$.members[0].total.averageScore").doesNotExist())
                .andExpect(jsonPath("$.members[0].total.hintRate").doesNotExist())
                .andExpect(jsonPath("$.members[0].lastActivityAt").doesNotExist());
    }

    @Test
    void activityInOtherGroupsIsNotCounted() throws Exception {
        // bob이 따로 만든 그룹에서 한 질문과 퀴즈는 이 그룹 현황에 안 나온다
        Long otherGroup = testUsers.groupOwnedBy(bob);
        Long otherDoc = fixture.document("net.pdf", bob.getId(), otherGroup);
        fixture.ask(otherDoc, bob.getId(), "다른 그룹 질문");
        StatsFixture.QuizIds other = fixture.quiz(otherDoc, bob.getId(), 1);
        mockMvc.perform(post("/api/quizzes/{id}/attempts", other.quizId()).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[{\"questionId\":" + other.questionIds().get(0) + ",\"selectedIndex\":0}]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/groups/{g}/stats", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob)))
                .andExpect(jsonPath("$.members[1].total.quizCount").value(0))
                .andExpect(jsonPath("$.members[1].total.questionCount").value(2));
    }

    @Test
    void hintRateIsShareOfSubmittedQuestionsWithHelp() throws Exception {
        String aliceToken = testUsers.bearer(alice);
        // alice: 4문제 중 1번은 글 힌트, 2번은 근거 페이지 힌트 → 2/4 = 50%. bob: 힌트 없이 → 0%
        mockMvc.perform(post("/api/quizzes/{q}/questions/{id}/hint", quiz.quizId(), quiz.questionIds().get(0))
                .header(HttpHeaders.AUTHORIZATION, aliceToken)).andExpect(status().isOk());
        mockMvc.perform(post("/api/quizzes/{q}/questions/{id}/source-hint", quiz.quizId(), quiz.questionIds().get(1))
                .header(HttpHeaders.AUTHORIZATION, aliceToken)).andExpect(status().isOk());
        submit(alice, 0, 1, 2, 3);
        submit(bob, 0, 1, 2, 3);

        mockMvc.perform(get("/api/groups/{g}/stats", groupId).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(jsonPath("$.members[0].total.hintRate").value(50))
                .andExpect(jsonPath("$.members[0].recent.hintRate").value(50))
                .andExpect(jsonPath("$.members[0].total.averageScore").value(100)) // 힌트를 써도 점수는 그대로
                .andExpect(jsonPath("$.members[1].total.hintRate").value(0));
    }

    @Test
    void outsiderGets403() throws Exception {
        mockMvc.perform(get("/api/groups/{g}/stats", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.newBearer()))
                .andExpect(status().isForbidden());
    }

    /** 문제 순서대로 고른 보기로 제출 */
    private void submit(User user, int... selected) throws Exception {
        List<String> items = new java.util.ArrayList<>();
        for (int i = 0; i < selected.length; i++) {
            items.add("{\"questionId\":" + quiz.questionIds().get(i) + ",\"selectedIndex\":" + selected[i] + "}");
        }
        mockMvc.perform(post("/api/quizzes/{id}/attempts", quiz.quizId()).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[" + String.join(",", items) + "]}"))
                .andExpect(status().isCreated());
    }
}
