package com.studyai.backend.home;

import com.studyai.backend.chat.ChatHistoryService;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 메인 화면 API: 내 그룹의 문서, 내 질문만. 처음 가입한 사람은 빈 목록과 204 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class HomeApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    DocumentRepository documentRepository;

    @Autowired
    ChatHistoryService historyService;

    User alice;
    String a;
    Long aliceGroup;
    Long otherGroup;

    @BeforeEach
    void setUp() {
        alice = testUsers.create("alice");
        a = testUsers.bearer(alice);
        aliceGroup = testUsers.groupOwnedBy(alice);
        otherGroup = testUsers.groupOwnedBy(testUsers.create("bob")); // alice는 멤버가 아님
    }

    @Test
    void recentDocumentsFromMyGroupsOnlyNewestFirstMaxFive() throws Exception {
        for (int i = 1; i <= 6; i++) {
            save("doc" + i + ".pdf", aliceGroup);
        }
        save("bob-only.pdf", otherGroup);

        mockMvc.perform(get("/api/me/recent-documents").header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].fileName").value("doc6.pdf"))
                .andExpect(jsonPath("$[0].groupName").value("alice의 그룹"))
                .andExpect(jsonPath("$[0].status").value("PROCESSING"))
                .andExpect(jsonPath("$[4].fileName").value("doc2.pdf"));
    }

    @Test
    void recentQuestionsAndContinueUseMyQuestionsOnly() throws Exception {
        Long os = save("os.pdf", aliceGroup);
        Long net = save("net.pdf", aliceGroup);
        historyService.saveQuestion(os, alice.getId(), "스레드가 뭐야?");
        historyService.saveAnswer(os, alice.getId(), "실행 단위예요", List.of(1)); // 답변은 목록에 안 나온다
        historyService.saveQuestion(net, alice.getId(), "TCP 흐름 제어는?");
        historyService.saveQuestion(net, testUsers.create("carol").getId(), "다른 사람 질문");

        mockMvc.perform(get("/api/me/recent-questions").header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].question").value("TCP 흐름 제어는?"))
                .andExpect(jsonPath("$[0].documentName").value("net.pdf"))
                .andExpect(jsonPath("$[1].question").value("스레드가 뭐야?"));

        mockMvc.perform(get("/api/me/continue").header(HttpHeaders.AUTHORIZATION, a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(net))
                .andExpect(jsonPath("$.groupName").value("alice의 그룹"))
                .andExpect(jsonPath("$.question").value("TCP 흐름 제어는?"));
    }

    @Test
    void newUserGetsEmptyListsAnd204() throws Exception {
        String fresh = testUsers.newBearer();
        mockMvc.perform(get("/api/me/recent-documents").header(HttpHeaders.AUTHORIZATION, fresh))
                .andExpect(content().json("[]"));
        mockMvc.perform(get("/api/me/recent-questions").header(HttpHeaders.AUTHORIZATION, fresh))
                .andExpect(content().json("[]"));
        mockMvc.perform(get("/api/me/continue").header(HttpHeaders.AUTHORIZATION, fresh))
                .andExpect(status().isNoContent());
    }

    private Long save(String fileName, Long groupId) {
        return documentRepository.save(Document.uploaded(fileName, alice.getId(), groupId)).getId();
    }
}
