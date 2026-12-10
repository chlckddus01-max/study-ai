package com.studyai.backend.chat;

import com.studyai.backend.document.DocumentAccess;

import static com.studyai.backend.support.TestUsers.loggedIn;

import com.studyai.backend.support.WebMvcSecurityTestConfig;
import org.springframework.context.annotation.Import;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 서비스를 목으로 바꿔 SSE 이벤트 형식만 검증한다. (검색·LLM 없음) */
@WebMvcTest(ChatController.class)
@Import(WebMvcSecurityTestConfig.class)
class ChatControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    DocumentChatService chatService;

    // 권한 검사는 DocumentAccessApiTest에서 확인한다. 여기서는 통과시킨다
    @MockitoBean
    DocumentAccess documentAccess;

    // 기록 저장은 ChatHistoryApiTest에서 DB로 확인한다. 여기서는 "언제 무엇을 저장하라고 부르는지"만 본다
    @MockitoBean
    ChatHistoryService historyService;

    @Test
    void streamsTokensThenDoneWithSources() throws Exception {
        when(chatService.chat(101L, "안녕?")).thenReturn(Flux.just(
                new DocumentChatService.ChatEvent.Token("안녕"),
                new DocumentChatService.ChatEvent.Token("하세요\n반가워요"),
                new DocumentChatService.ChatEvent.Done(List.of(3, 5))));

        String body = performChat("{\"question\":\"안녕?\"}");

        assertThat(body).containsSubsequence(
                "event:token", "data: {\"text\":\"안녕\"}",
                "event:token", "data: {\"text\":\"하세요\\n반가워요\"}",
                "event:done", "data: {\"sources\":[3,5]}");
        // 질문은 바로, 답변은 조각을 이어 붙여 출처와 함께 저장
        verify(historyService).saveQuestion(101L, 1L, "안녕?");
        verify(historyService).saveAnswer(101L, 1L, "안녕하세요\n반가워요", List.of(3, 5));
    }

    @Test
    void sendsErrorEvent() throws Exception {
        when(chatService.chat(101L, "안녕?")).thenReturn(Flux.just(
                new DocumentChatService.ChatEvent.Token("안"),
                new DocumentChatService.ChatEvent.Error("답변 생성 중 오류")));

        String body = performChat("{\"question\":\"안녕?\"}");

        assertThat(body).containsSubsequence("event:token", "event:error", "data: {\"message\":\"답변 생성 중 오류\"}");
        assertThat(body).doesNotContain("event:done");
        // 질문은 저장되지만, 실패한 답변은 저장하지 않는다
        verify(historyService).saveQuestion(101L, 1L, "안녕?");
        verify(historyService, never()).saveAnswer(anyLong(), anyLong(), anyString(), anyList());
    }

    @Test
    void blankOrTooLongQuestionIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/documents/101/chat").with(loggedIn(1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/documents/101/chat").with(loggedIn(1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + "가".repeat(2001) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    private String performChat(String json) throws Exception {
        MvcResult started = mockMvc.perform(post("/api/documents/101/chat").with(loggedIn(1))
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
