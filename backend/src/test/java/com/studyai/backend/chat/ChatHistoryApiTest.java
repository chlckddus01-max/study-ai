package com.studyai.backend.chat;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 채팅 기록: 내 대화만, 오래된 순, 최근 50개. 그룹 멤버가 아니면 403 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class ChatHistoryApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    GroupService groupService;

    @Autowired
    DocumentRepository documentRepository;

    @Autowired
    ChatHistoryService historyService;

    User alice;
    User bob;
    Long documentId;

    @BeforeEach
    void setUp() {
        alice = testUsers.create("alice");
        bob = testUsers.create("bob");
        GroupResponses.GroupDetail group = groupService.create(alice.getId(), "운영체제", null);
        groupService.join(bob.getId(), group.inviteCode());
        documentId = documentRepository.save(Document.uploaded("os.pdf", alice.getId(), group.id())).getId();
    }

    @Test
    void returnsOnlyMyMessagesOldestFirst() throws Exception {
        historyService.saveQuestion(documentId, alice.getId(), "스레드가 뭐야?");
        historyService.saveAnswer(documentId, alice.getId(), "실행 단위예요 (1쪽)", List.of(1));
        historyService.saveQuestion(documentId, bob.getId(), "B의 질문");

        mockMvc.perform(get("/api/documents/{id}/chat/history", documentId)
                        .header(HttpHeaders.AUTHORIZATION, testUsers.bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].role").value("USER"))
                .andExpect(jsonPath("$[0].content").value("스레드가 뭐야?"))
                .andExpect(jsonPath("$[0].sources").doesNotExist())
                .andExpect(jsonPath("$[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$[1].sources[0]").value(1));

        // 같은 그룹의 B에게는 A의 대화가 보이지 않는다
        mockMvc.perform(get("/api/documents/{id}/chat/history", documentId)
                        .header(HttpHeaders.AUTHORIZATION, testUsers.bearer(bob)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].content").value("B의 질문"));
    }

    @Test
    void keepsLatestFifty() throws Exception {
        for (int i = 1; i <= 55; i++) {
            historyService.saveQuestion(documentId, alice.getId(), "질문 " + i);
        }
        mockMvc.perform(get("/api/documents/{id}/chat/history", documentId)
                        .header(HttpHeaders.AUTHORIZATION, testUsers.bearer(alice)))
                .andExpect(jsonPath("$", hasSize(50)))
                .andExpect(jsonPath("$[0].content").value("질문 6"))
                .andExpect(jsonPath("$[49].content").value("질문 55"));
    }

    @Test
    void outsiderGets403() throws Exception {
        mockMvc.perform(get("/api/documents/{id}/chat/history", documentId)
                        .header(HttpHeaders.AUTHORIZATION, testUsers.newBearer()))
                .andExpect(status().isForbidden());
    }
}
