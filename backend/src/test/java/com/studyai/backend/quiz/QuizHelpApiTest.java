package com.studyai.backend.quiz;

import com.jayway.jsonpath.JsonPath;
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
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 퀴즈 도움: 글 힌트와 50:50. 정답은 제출 전에 내려주지 않고, 사용 기록은 서버가 제출에 묶는다 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class QuizHelpApiTest {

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
    Long quizId;
    List<Long> questionIds = new ArrayList<>(); // 정답: 0번 문제 → 보기 0, 1번 → 1, 2번 → 2. 2번 문제는 힌트 없음(예전 퀴즈)

    @BeforeEach
    void setUp() {
        User alice = testUsers.create("alice");
        User bob = testUsers.create("bob");
        a = testUsers.bearer(alice);
        b = testUsers.bearer(bob);
        GroupResponses.GroupDetail group = groupService.create(alice.getId(), "운영체제", null);
        groupService.join(bob.getId(), group.inviteCode());
        Long documentId = documentRepository.save(Document.uploaded("os.pdf", alice.getId(), group.id())).getId();

        Quiz quiz = quizRepository.save(new Quiz(documentId, alice.getId(), 3, null));
        quizId = quiz.getId();
        for (int i = 0; i < 3; i++) {
            String hint = i < 2 ? "힌트 " + (i + 1) : null;
            questionIds.add(questionRepository.save(new QuizQuestion(quiz, i + 1, "문제 " + (i + 1),
                    List.of("가", "나", "다", "라"), i, "해설 " + (i + 1), 1, hint)).getId());
        }
    }

    @Test
    void viewTellsOnlyWhetherAHintExists() throws Exception {
        String body = view(a)
                .andExpect(jsonPath("$.questions[0].hasHint").value(true))
                .andExpect(jsonPath("$.questions[0].hint").doesNotExist())
                .andExpect(jsonPath("$.questions[2].hasHint").value(false))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("힌트 1", "answerIndex");
    }

    @Test
    void hintIsRecordedAndMarkedOnTheSubmittedAnswer() throws Exception {
        help(a, 0, "hint").andExpect(status().isOk()).andExpect(jsonPath("$.hint").value("힌트 1"));
        help(a, 0, "hint").andExpect(status().isOk()); // 다시 눌러도 기록은 한 번
        // 새로고침해도 받은 힌트가 다시 보인다. 다른 사람(bob)에게는 안 보인다
        view(a).andExpect(jsonPath("$.questions[0].hint").value("힌트 1"));
        view(b).andExpect(jsonPath("$.questions[0].hint").doesNotExist());

        submit(a, 0, 1, 2)
                .andExpect(jsonPath("$.score").value(3)) // 점수는 그대로
                .andExpect(jsonPath("$.results[0].hintUsed").value(true))
                .andExpect(jsonPath("$.results[0].fiftyFiftyUsed").value(false))
                .andExpect(jsonPath("$.results[1].hintUsed").value(false));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quiz_help_usages WHERE question_id = ?",
                Integer.class, questionIds.get(0))).isOne();

        // 다시 풀기: 이전 풀이에서 쓴 힌트는 새 풀이에 넘어오지 않는다
        view(a).andExpect(jsonPath("$.questions[0].hint").doesNotExist());
        submit(a, 0, 1, 2).andExpect(jsonPath("$.results[0].hintUsed").value(false));
        assertThat(jdbc.queryForList("""
                SELECT qa.hint_used FROM quiz_answers qa JOIN quiz_attempts t ON t.id = qa.attempt_id
                WHERE qa.question_id = ? ORDER BY t.id""", Boolean.class, questionIds.get(0)))
                .containsExactly(true, false);
    }

    @Test
    void fiftyFiftyRemovesTwoWrongOptionsAndAlwaysTheSameTwo() throws Exception {
        for (int i = 0; i < 3; i++) {
            String body = help(a, i, "fifty-fifty")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.removedOptions", hasSize(2)))
                    .andExpect(jsonPath("$.removedOptions", not(hasItem(i)))) // 문제 i의 정답은 i번 보기
                    .andReturn().getResponse().getContentAsString();
            List<Integer> first = JsonPath.read(body, "$.removedOptions");
            // 여러 번 요청해도 같은 2개 → 지워진 보기를 모아 정답을 알아낼 수 없다
            for (int repeat = 0; repeat < 3; repeat++) {
                help(a, i, "fifty-fifty").andExpect(jsonPath("$.removedOptions").value(first));
            }
            view(a).andExpect(jsonPath("$.questions[" + i + "].removedOptions").value(first));
        }
        submit(a, 0, null, null)
                .andExpect(jsonPath("$.results[0].fiftyFiftyUsed").value(true))
                .andExpect(jsonPath("$.results[2].fiftyFiftyUsed").value(true))
                .andExpect(jsonPath("$.results[2].hintUsed").value(false));
    }

    @Test
    void oldQuestionWithoutHintOnlyOffersFiftyFifty() throws Exception {
        help(a, 2, "hint").andExpect(status().isNotFound());
        help(a, 2, "fifty-fifty").andExpect(status().isOk());
        submit(a, 0, 1, 2).andExpect(jsonPath("$.results[2].hintUsed").value(false));
    }

    @Test
    void unknownQuestionIs404AndOutsiderIs403() throws Exception {
        mockMvc.perform(post("/api/quizzes/{q}/questions/{id}/hint", quizId, 999999).header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/quizzes/{q}/questions/{id}/fifty-fifty", 999999, questionIds.get(0))
                .header(HttpHeaders.AUTHORIZATION, a)).andExpect(status().isNotFound());
        help(testUsers.newBearer(), 0, "hint").andExpect(status().isForbidden());
        help(testUsers.newBearer(), 0, "fifty-fifty").andExpect(status().isForbidden());
    }

    private ResultActions view(String bearer) throws Exception {
        return mockMvc.perform(get("/api/quizzes/{id}", quizId).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk());
    }

    private ResultActions help(String bearer, int questionNo, String kind) throws Exception {
        return mockMvc.perform(post("/api/quizzes/{q}/questions/{id}/" + kind, quizId, questionIds.get(questionNo))
                .header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private ResultActions submit(String bearer, Integer... selected) throws Exception {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < selected.length; i++) {
            items.add("{\"questionId\":" + questionIds.get(i) + ",\"selectedIndex\":" + selected[i] + "}");
        }
        return mockMvc.perform(post("/api/quizzes/{id}/attempts", quizId).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[" + String.join(",", items) + "]}"))
                .andExpect(status().isCreated());
    }
}
