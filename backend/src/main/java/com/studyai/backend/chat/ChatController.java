package com.studyai.backend.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 문서 채팅. 답변을 SSE(Server-Sent Events)로 조각조각 흘려 보낸다.
 *
 * <pre>
 * event: token          ← 답변 조각 (여러 번)
 * data: {"text":"안녕"}
 *
 * event: done           ← 끝. 출처 페이지 목록 (지금은 RAG 전이라 빈 배열)
 * data: {"sources":[]}
 *
 * event: error          ← LLM 호출 실패 시 (이후 스트림 종료)
 * data: {"message":"..."}
 * </pre>
 *
 * data를 JSON으로 감싸는 이유: SSE는 줄바꿈으로 이벤트를 구분하므로, 답변에 들어 있는 줄바꿈·앞 공백을
 * 그대로 보내면 깨질 수 있다. JSON 문자열로 보내면 "\n"으로 이스케이프되어 안전하다.
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class ChatController {

    private final ChatClient chatClient;

    @PostMapping(value = "/{documentId}/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Object>> chat(@PathVariable Long documentId,
                                              @Valid @RequestBody ChatRequest request) {
        // documentId는 RAG 단계에서 "이 문서 안에서만 검색"하는 데 쓸 예정. 지금은 일반 답변만.
        Flux<ServerSentEvent<Object>> tokens = chatClient.prompt()
                .user(request.question())
                .stream()        // call() 대신 stream(): 답변 전체를 기다리지 않고 조각이 생기는 대로 받는다
                .content()       // Flux<String> — 글자 조각들의 흐름
                .map(text -> event("token", new TokenData(text)));

        return tokens
                .concatWith(Flux.just(event("done", new DoneData(List.of()))))
                .onErrorResume(e -> {
                    log.warn("채팅 답변 생성 실패 documentId={}: {}", documentId, e.getMessage());
                    return Flux.just(event("error", new ErrorData("답변 생성 중 오류가 발생했습니다.")));
                });
    }

    private static ServerSentEvent<Object> event(String name, Object data) {
        return ServerSentEvent.builder(data).event(name).build();
    }

    public record ChatRequest(@NotBlank String question) {
    }

    record TokenData(String text) {
    }

    record DoneData(List<Integer> sources) {
    }

    record ErrorData(String message) {
    }
}
