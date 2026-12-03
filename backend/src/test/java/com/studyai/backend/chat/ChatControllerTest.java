package com.studyai.backend.chat;

import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** ChatClient를 목으로 바꿔 SSE 이벤트 형식만 검증한다. (실제 LLM 호출 없음) */
@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean(answers = Answers.RETURNS_DEEP_STUBS)
    ChatClient chatClient;

    @Test
    void streamsTokensThenDone() throws Exception {
        when(chatClient.prompt().user("안녕?").stream().content())
                .thenReturn(Flux.just("안녕", "하세요\n반가워요"));

        String body = performChat("{\"question\":\"안녕?\"}");

        assertThat(body).containsSubsequence(
                "event:token", "data: {\"text\":\"안녕\"}",
                "event:token", "data: {\"text\":\"하세요\\n반가워요\"}",
                "event:done", "data: {\"sources\":[]}");
    }

    @Test
    void sendsErrorEventWhenLlmFails() throws Exception {
        when(chatClient.prompt().user("안녕?").stream().content())
                .thenReturn(Flux.concat(Flux.just("안"), Flux.error(new RuntimeException("503"))));

        String body = performChat("{\"question\":\"안녕?\"}");

        assertThat(body).containsSubsequence("event:token", "event:error");
        assertThat(body).doesNotContain("event:done");
    }

    @Test
    void blankQuestionIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/documents/101/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    private String performChat(String json) throws Exception {
        MvcResult started = mockMvc.perform(post("/api/documents/101/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content(json))
                .andExpect(request().asyncStarted())
                .andReturn();
        MvcResult done = mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn();
        return done.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
