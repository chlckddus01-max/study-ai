package com.studyai.backend.group;

import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 그룹 나가기·방장 넘기기·내보내기·초대 코드 재발급, 데모 그룹 보호 (실제 PostgreSQL, 롤백).
 * 데모 계정 이메일은 이 테스트에서만 다른 값으로 바꾼다 (개발 DB에 진짜 데모 계정이 이미 있으므로)
 */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key", "app.demo.email=demo-guard@test.local"})
@AutoConfigureMockMvc
@Transactional
class GroupMembershipApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    GroupService groupService;

    @Autowired
    DocumentRepository documentRepository;

    @Autowired
    JdbcTemplate jdbc;

    User alice; // 방장
    User bob;   // 멤버
    String aliceToken;
    String bobToken;
    Long groupId;
    String inviteCode;

    @BeforeEach
    void setUp() {
        alice = testUsers.create("alice");
        bob = testUsers.create("bob");
        aliceToken = testUsers.bearer(alice);
        bobToken = testUsers.bearer(bob);
        GroupResponses.GroupDetail group = groupService.create(alice.getId(), "운영체제", null);
        groupId = group.id();
        inviteCode = group.inviteCode();
        groupService.join(bob.getId(), inviteCode);
    }

    // ── 나가기 ──

    @Test
    void memberLeavesAndTheirDocumentsStayInGroup() throws Exception {
        Long doc = documentRepository.save(Document.uploaded("bob.pdf", bob.getId(), groupId)).getId();

        mockMvc.perform(delete("/api/groups/{g}/members/me", groupId).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/groups/{g}", groupId).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/groups/me").header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/groups/{g}", groupId).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.documentCount").value(1));
        assertThat(documentRepository.findById(doc)).isPresent();
    }

    @Test
    void ownerWithOtherMembersMustTransferFirst() throws Exception {
        mockMvc.perform(delete("/api/groups/{g}/members/me", groupId).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("방장을 다른 멤버에게 넘긴 뒤 나갈 수 있어요"));
    }

    @Test
    void ownerAloneIsToldToDeleteGroup() throws Exception {
        Long solo = groupService.create(alice.getId(), "혼자", null).id();
        mockMvc.perform(delete("/api/groups/{g}/members/me", solo).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("그룹 삭제를 이용해 주세요"));
    }

    @Test
    void nonMemberCannotLeave() throws Exception {
        mockMvc.perform(delete("/api/groups/{g}/members/me", groupId).header(HttpHeaders.AUTHORIZATION, testUsers.newBearer()))
                .andExpect(status().isForbidden());
    }

    // ── 방장 넘기기 ──

    @Test
    void ownerTransfersThenCanLeave() throws Exception {
        transfer(aliceToken, bob.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRole").value("MEMBER"))
                .andExpect(jsonPath("$.members[?(@.nickname == 'bob')].role").value("OWNER"))
                .andExpect(jsonPath("$.members[?(@.nickname == 'alice')].role").value("MEMBER"));
        Long ownerId = jdbc.queryForObject("SELECT owner_id FROM study_groups WHERE id = ?", Long.class, groupId);
        assertThat(ownerId).isEqualTo(bob.getId());

        mockMvc.perform(delete("/api/groups/{g}/members/me", groupId).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void transferNeedsOwnerAndCurrentMember() throws Exception {
        transfer(bobToken, bob.getId()).andExpect(status().isForbidden()); // 방장이 아님
        transfer(aliceToken, testUsers.create("carol").getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("이 그룹의 멤버에게만 방장을 넘길 수 있어요"));
        transfer(aliceToken, alice.getId()).andExpect(status().isBadRequest());
    }

    // ── 내보내기 ──

    @Test
    void removedMemberCannotRejoinWithOldInviteCode() throws Exception {
        mockMvc.perform(delete("/api/groups/{g}/members/{u}", groupId, bob.getId()).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.inviteCode").value(not(inviteCode))); // 내보내면 초대 코드도 바뀐다

        mockMvc.perform(get("/api/groups/{g}", groupId).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isForbidden());
        join(bobToken, inviteCode).andExpect(status().isNotFound());
    }

    @Test
    void onlyOwnerRemovesAndNotThemselves() throws Exception {
        mockMvc.perform(delete("/api/groups/{g}/members/{u}", groupId, alice.getId()).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/groups/{g}/members/{u}", groupId, alice.getId()).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/groups/{g}/members/{u}", groupId, testUsers.create("carol").getId())
                        .header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isNotFound());
    }

    // ── 초대 코드 재발급 ──

    @Test
    void reissuedCodeReplacesOldOneImmediately() throws Exception {
        String body = mockMvc.perform(post("/api/groups/{g}/invite-code", groupId).header(HttpHeaders.AUTHORIZATION, aliceToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newCode = body.replaceAll(".*\"inviteCode\":\"([A-Z0-9]+)\".*", "$1");
        assertThat(newCode).hasSize(8).isNotEqualTo(inviteCode);

        String carol = testUsers.newBearer();
        join(carol, inviteCode).andExpect(status().isNotFound());
        join(carol, newCode).andExpect(status().isOk());

        mockMvc.perform(post("/api/groups/{g}/invite-code", groupId).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isForbidden());
    }

    // ── 데모 그룹 보호 ──

    @Test
    void demoAccountCannotLeaveOrTransferDemoGroup() throws Exception {
        User demo = testUsers.save(User.create("demo-guard@test.local", "{test}x", "데모"));
        String demoToken = testUsers.bearer(demo);
        GroupResponses.GroupDetail demoGroup = groupService.create(demo.getId(), "데모 그룹", null); // 데모 계정의 첫 그룹
        groupService.join(bob.getId(), demoGroup.inviteCode());

        mockMvc.perform(delete("/api/groups/{g}/members/me", demoGroup.id()).header(HttpHeaders.AUTHORIZATION, demoToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(DemoGroupPolicy.MESSAGE));
        transfer(demoToken, bob.getId(), demoGroup.id()).andExpect(status().isForbidden());

        // 데모 그룹의 다른 멤버는 나갈 수 있다
        mockMvc.perform(delete("/api/groups/{g}/members/me", demoGroup.id()).header(HttpHeaders.AUTHORIZATION, bobToken))
                .andExpect(status().isNoContent());
        // 데모 계정의 다른 그룹은 보호 대상이 아니다 (혼자인 방장 → 일반 규칙대로 409)
        Long other = groupService.create(demo.getId(), "다른 그룹", null).id();
        mockMvc.perform(delete("/api/groups/{g}/members/me", other).header(HttpHeaders.AUTHORIZATION, demoToken))
                .andExpect(status().isConflict());
    }

    private ResultActions transfer(String token, Long userId) throws Exception {
        return transfer(token, userId, groupId);
    }

    private ResultActions transfer(String token, Long userId, Long group) throws Exception {
        return mockMvc.perform(post("/api/groups/{g}/owner", group).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":" + userId + "}"));
    }

    private ResultActions join(String token, String code) throws Exception {
        return mockMvc.perform(post("/api/groups/join").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"));
    }
}
