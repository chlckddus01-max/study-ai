package com.studyai.backend.ai;

import static com.studyai.backend.support.TestUsers.loggedIn;

import com.studyai.backend.support.WebMvcSecurityTestConfig;
import org.springframework.context.annotation.Import;

import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 실제 LLM을 부르지 않고 ChatClient를 목으로 대체해 컨트롤러 동작만 검증한다. */
@WebMvcTest(AiTestController.class)
@Import(WebMvcSecurityTestConfig.class)
class AiTestControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean(answers = Answers.RETURNS_DEEP_STUBS)
    ChatClient chatClient;

    @Test
    void returnsAnswer() throws Exception {
        when(chatClient.prompt().user("안녕?").call().content()).thenReturn("안녕하세요!");

        mockMvc.perform(get("/api/ai/test").with(loggedIn(1)).param("q", "안녕?"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value("안녕?"))
                .andExpect(jsonPath("$.answer").value("안녕하세요!"));
    }

    @Test
    void missingQuestionIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/ai/test").with(loggedIn(1)))
                .andExpect(status().isBadRequest());
    }
}
