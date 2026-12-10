package com.studyai.backend.group;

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

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 그룹 만들기·참여·권한을 실제 PostgreSQL로 검증 (롤백) */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class GroupApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    JdbcTemplate jdbc;

    User alice;
    User bob;
    String aliceToken;
    String bobToken;

    @BeforeEach
    void users() {
        alice = testUsers.create("alice");
        bob = testUsers.create("bob");
        aliceToken = testUsers.bearer(alice);
        bobToken = testUsers.bearer(bob);
    }

    @Test
    void creatorBecomesOwnerAndGetsInviteCode() throws Exception {
        createGroup(aliceToken, "운영체제 스터디", "매주 화요일")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("운영체제 스터디"))
                .andExpect(jsonPath("$.myRole").value("OWNER"))
                .andExpect(jsonPath("$.inviteCode").value(matchesPattern("[A-Z2-9]{8}")))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.members[0].nickname").value("alice"));

        mockMvc.perform(get("/api/groups/me").header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].memberCount").value(1))
                .andExpect(jsonPath("$[0].documentCount").value(0));
    }

    @Test
    void joinWithInviteCodeAndJoiningTwiceIsStillOk() throws Exception {
        long groupId = id(createGroup(aliceToken, "알고리즘", null));
        String code = jdbc.queryForObject("SELECT invite_code FROM study_groups WHERE id = ?", String.class, groupId);

        // 소문자·공백이 섞여도 참여된다
        join(bobToken, "  " + code.toLowerCase() + " ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(groupId))
                .andExpect(jsonPath("$.myRole").value("MEMBER"))
                .andExpect(jsonPath("$.memberCount").value(2));
        join(bobToken, code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberCount").value(2));
    }

    @Test
    void unknownInviteCodeIs404() throws Exception {
        join(bobToken, "ZZZZZZZZ")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("초대 코드를 찾을 수 없어요. 코드를 다시 확인해 주세요"));
    }

    @Test
    void nonMemberCannotSeeGroupDetail() throws Exception {
        long groupId = id(createGroup(aliceToken, "비밀 스터디", null));

        mockMvc.perform(get("/api/groups/{id}", groupId).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(GroupAccess.NOT_MEMBER_MESSAGE));
        mockMvc.perform(get("/api/groups/{id}", 999_999_999).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void myGroupsCountsMembersAndDocumentsPerGroup() throws Exception {
        long first = id(createGroup(aliceToken, "첫 그룹", null));
        long second = id(createGroup(aliceToken, "둘째 그룹", null));
        insertDocument(alice.getId(), second);
        insertDocument(alice.getId(), second);
        join(bobToken, jdbc.queryForObject("SELECT invite_code FROM study_groups WHERE id = ?", String.class, second));

        mockMvc.perform(get("/api/groups/me").header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(jsonPath("$[0].documentCount").value(0))
                .andExpect(jsonPath("$[1].id").value(second))
                .andExpect(jsonPath("$[1].memberCount").value(2))
                .andExpect(jsonPath("$[1].documentCount").value(2));
        // bob에게는 참여한 그룹 하나만
        mockMvc.perform(get("/api/groups/me").header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].myRole").value("MEMBER"));
    }

    @Test
    void blankNameIs400() throws Exception {
        createGroup(aliceToken, " ", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("name"));
    }

    @Test
    void groupApisNeedLogin() throws Exception {
        mockMvc.perform(get("/api/groups/me")).andExpect(status().isUnauthorized());
    }

    private ResultActions createGroup(String token, String name, String description) throws Exception {
        String desc = description == null ? "null" : "\"" + description + "\"";
        return mockMvc.perform(post("/api/groups").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"description\":" + desc + "}"));
    }

    private ResultActions join(String token, String code) throws Exception {
        return mockMvc.perform(post("/api/groups/join").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"inviteCode\":\"" + code + "\"}"));
    }

    private long id(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1"));
    }

    private void insertDocument(Long userId, Long groupId) {
        jdbc.update("""
                INSERT INTO documents (file_name, status, progress, uploaded_at, user_id, group_id)
                VALUES ('a.pdf', 'DONE', 100, now(), ?, ?)""", userId, groupId);
    }
}
