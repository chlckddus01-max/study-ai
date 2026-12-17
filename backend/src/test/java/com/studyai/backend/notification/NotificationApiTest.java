package com.studyai.backend.notification;

import com.studyai.backend.group.GroupResponses;
import com.studyai.backend.group.GroupService;
import com.studyai.backend.quiz.QuizAi;
import com.studyai.backend.rag.FakeEmbeddings;
import com.studyai.backend.summary.SummaryAi;
import com.studyai.backend.support.TestPdfs;
import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 알림: 언제 누구에게 생기는지 + API.
 * 이 테스트는 @Transactional(롤백)을 쓰지 않는다. 알림은 원래 작업이 "커밋된 뒤"에 만들어지는데,
 * 롤백 테스트에서는 커밋이 일어나지 않아 알림도 생기지 않기 때문. 대신 끝날 때 만든 데이터를 직접 지운다.
 */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key", "app.demo.email=demo-delete@test.local"})
@AutoConfigureMockMvc
class NotificationApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    GroupService groupService;

    @Autowired
    NotificationRepository repository;

    @Autowired
    NotificationService service;

    @Autowired
    TransactionTemplate tx;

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
    User carol; // 멤버
    Long groupId;
    String inviteCode;
    final List<Long> groupsToDelete = new ArrayList<>();

    @BeforeEach
    void setUp() {
        FakeEmbeddings.stub(embeddingModel);
        when(quizAi.generate(anyString(), anyInt(), anyInt(), any())).thenReturn(new QuizAi.QuizDraft(List.of(
                new QuizAi.DraftQuestion("문제", List.of("A", "B", "C", "D"), 0, "해설", 1, "힌트"))));
        alice = testUsers.create("alice");
        bob = testUsers.create("bob");
        carol = testUsers.create("carol");
        GroupResponses.GroupDetail group = groupService.create(alice.getId(), "운영체제", null);
        groupId = group.id();
        groupsToDelete.add(groupId);
        inviteCode = group.inviteCode();
    }

    @AfterEach
    void cleanUp() {
        List<Long> users = List.of(alice.getId(), bob.getId(), carol.getId());
        for (Long g : groupsToDelete) {
            Long owner = jdbc.queryForList("SELECT owner_id FROM study_groups WHERE id = ?", Long.class, g)
                    .stream().findFirst().orElse(null);
            if (owner != null) groupService.delete(g, owner, jdbc.queryForObject(
                    "SELECT name FROM study_groups WHERE id = ?", String.class, g));
        }
        for (Long u : users) {
            jdbc.update("DELETE FROM notifications WHERE user_id = ?", u);
            jdbc.update("DELETE FROM users WHERE id = ?", u);
        }
    }

    @Test
    void joinNotifiesOnlyTheOwnerAndOnlyOnce() {
        groupService.join(bob.getId(), inviteCode);
        groupService.join(bob.getId(), inviteCode); // 이미 멤버 → 알림 없음

        assertThat(types(alice)).containsExactly("MEMBER_JOINED");
        assertThat(repository.findByUserIdOrderByIdDesc(alice.getId(), org.springframework.data.domain.Limit.of(1))
                .getFirst().getBody()).isEqualTo("bob님이 들어왔어요");
        assertThat(types(bob)).isEmpty(); // 행동한 본인에게는 보내지 않는다
    }

    @Test
    void uploadNotifiesOtherMembersAndEmbeddingResultGoesToTheUploader() throws Exception {
        groupService.join(bob.getId(), inviteCode);
        groupService.join(carol.getId(), inviteCode);
        long doc = upload(bob);

        assertThat(types(alice)).containsExactly("DOCUMENT_UPLOADED", "MEMBER_JOINED", "MEMBER_JOINED");
        assertThat(types(carol)).containsExactly("DOCUMENT_UPLOADED");
        assertThat(types(bob)).containsExactly("EMBEDDING_DONE"); // 올린 사람은 "새 문서" 대신 완료 알림만
        Notification uploaded = latest(carol);
        assertThat(uploaded.getTitle()).isEqualTo("운영체제에 새 문서");
        assertThat(uploaded.getBody()).isEqualTo("bob님이 os.pdf을(를) 올렸어요");
        assertThat(uploaded.getLink()).isEqualTo("/documents/" + doc);
        assertThat(latest(bob).getLink()).isEqualTo("/documents/" + doc);
    }

    @Test
    void newQuizNotifiesOtherMembers() throws Exception {
        groupService.join(bob.getId(), inviteCode);
        long doc = upload(alice);
        String body = mockMvc.perform(post("/api/documents/{id}/quizzes", doc).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"count\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long quizId = Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1"));

        assertThat(latest(alice).getType()).isEqualTo("QUIZ_CREATED");
        assertThat(latest(alice).getLink()).isEqualTo("/quizzes/" + quizId);
        assertThat(types(bob)).doesNotContain("QUIZ_CREATED");
    }

    @Test
    void newOwnerAndRemovedMemberAreNotified() {
        groupService.join(bob.getId(), inviteCode);
        groupService.join(carol.getId(), inviteCode);
        groupService.removeMember(groupId, alice.getId(), carol.getId());
        groupService.transferOwner(groupId, alice.getId(), bob.getId());

        assertThat(latest(carol).getType()).isEqualTo("MEMBER_REMOVED");
        assertThat(latest(carol).getLink()).isEqualTo("/");
        assertThat(latest(bob).getType()).isEqualTo("OWNER_ASSIGNED");
        assertThat(latest(bob).getBody()).isEqualTo("alice님이 운영체제의 방장을 넘겼어요");
    }

    @Test
    void rolledBackWorkCreatesNoNotification() {
        groupService.join(bob.getId(), inviteCode);
        tx.executeWithoutResult(status -> {
            groupService.transferOwner(groupId, alice.getId(), bob.getId());
            status.setRollbackOnly(); // 방장 넘기기가 취소됨 → "방장이 됐어요" 알림도 없어야 한다
        });

        assertThat(types(bob)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT owner_id FROM study_groups WHERE id = ?", Long.class, groupId))
                .isEqualTo(alice.getId());
    }

    @Test
    void listIsNewestFirstWithCursorPaging() throws Exception {
        for (int i = 1; i <= 25; i++) {
            repository.save(new Notification(alice.getId(), NotificationType.MEMBER_JOINED, "알림 " + i, "본문", "/"));
        }
        String token = testUsers.bearer(alice);
        String first = mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(20)))
                .andExpect(jsonPath("$.items[0].title").value("알림 25"))
                .andExpect(jsonPath("$.items[19].title").value("알림 6"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andReturn().getResponse().getContentAsString();
        String cursor = first.replaceAll(".*\"nextCursor\":(\\d+).*", "$1");

        mockMvc.perform(get("/api/notifications").param("cursor", cursor).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.items", hasSize(5)))
                .andExpect(jsonPath("$.items[0].title").value("알림 5"))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
        // 다른 사람에게는 보이지 않는다
        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob)))
                .andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void readOneAndReadAll() throws Exception {
        Long first = repository.save(new Notification(alice.getId(), NotificationType.MEMBER_JOINED, "1", "b", "/")).getId();
        repository.save(new Notification(alice.getId(), NotificationType.MEMBER_JOINED, "2", "b", "/"));
        repository.save(new Notification(alice.getId(), NotificationType.MEMBER_JOINED, "3", "b", "/"));
        String token = testUsers.bearer(alice);

        mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.count").value(3));
        mockMvc.perform(post("/api/notifications/{id}/read", first).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
        mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.count").value(2));
        // 남의 알림은 읽음 처리할 수 없다 (있는지도 알려 주지 않게 404)
        mockMvc.perform(post("/api/notifications/{id}/read", first).header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/notifications/read-all").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.updated").value(2));
        mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.count").value(0));
        mockMvc.perform(get("/api/notifications/unread-count")).andExpect(status().isUnauthorized());
    }

    @Test
    void deletesNotificationsOlderThan30Days() {
        Long old = repository.save(new Notification(alice.getId(), NotificationType.MEMBER_JOINED, "old", "b", "/")).getId();
        Long recent = repository.save(new Notification(alice.getId(), NotificationType.MEMBER_JOINED, "new", "b", "/")).getId();
        jdbc.update("UPDATE notifications SET created_at = ? WHERE id = ?", LocalDateTime.now().minusDays(31), old);
        jdbc.update("UPDATE notifications SET created_at = ? WHERE id = ?", LocalDateTime.now().minusDays(29), recent);

        service.deleteOld(LocalDateTime.now());

        assertThat(repository.findById(old)).isEmpty();
        assertThat(repository.findById(recent)).isPresent();
    }

    private long upload(User user) throws Exception {
        String body = mockMvc.perform(multipart("/api/groups/{g}/documents", groupId)
                        .file(new MockMultipartFile("file", "os.pdf", MediaType.APPLICATION_PDF_VALUE,
                                TestPdfs.pages("A process is a program in execution with its own address space.")))
                        .header(HttpHeaders.AUTHORIZATION, testUsers.bearer(user)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("^\\{\"id\":(\\d+).*", "$1"));
    }

    /** 받은 알림 종류 (최신순) */
    private List<String> types(User user) {
        return jdbc.queryForList("SELECT type FROM notifications WHERE user_id = ? ORDER BY id DESC", String.class, user.getId());
    }

    private Notification latest(User user) {
        return repository.findByUserIdOrderByIdDesc(user.getId(), org.springframework.data.domain.Limit.of(1)).getFirst();
    }
}
