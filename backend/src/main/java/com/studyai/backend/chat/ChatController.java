package com.studyai.backend.chat;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.document.DocumentAccess;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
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
 * 문서 채팅. 답변을 SSE로 스트리밍한다.
 *
 * <pre>
 * event: token          ← 답변 조각 (여러 번)
 * data: {"text":"안녕"}
 *
 * event: done           ← 끝. 출처 페이지 번호 (근거를 못 찾았으면 빈 배열)
 * data: {"sources":[3,5]}
 *
 * event: error          ← 실패 (이후 스트림 종료). message는 화면에 그대로 보여 줄 수 있는 문장
 * data: {"message":"..."}
 * </pre>
 *
 * data를 JSON으로 감싸는 이유: SSE는 줄바꿈으로 이벤트를 구분하므로, 답변에 들어 있는 줄바꿈·앞 공백을
 * 그대로 보내면 깨질 수 있다. JSON 문자열로 보내면 "\n"으로 이스케이프되어 안전하다.
 */
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class ChatController {

    private final DocumentChatService chatService;
    private final DocumentAccess documentAccess;

    @PostMapping(value = "/{documentId}/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Object>> chat(@AuthenticationPrincipal AuthUser user,
                                              @PathVariable Long documentId,
                                              @Valid @RequestBody ChatRequest request) {
        // 스트림을 시작하기 전에 권한을 확인한다 → 멤버가 아니면 SSE가 아니라 일반 403/404 JSON 응답
        documentAccess.requireMember(documentId, user.id());
        return chatService.chat(documentId, request.question()).map(ChatController::toSse);
    }

    private static ServerSentEvent<Object> toSse(DocumentChatService.ChatEvent event) {
        return switch (event) {
            case DocumentChatService.ChatEvent.Token t -> sse("token", new TokenData(t.text()));
            case DocumentChatService.ChatEvent.Done d -> sse("done", new DoneData(d.sources()));
            case DocumentChatService.ChatEvent.Error e -> sse("error", new ErrorData(e.message()));
        };
    }

    private static ServerSentEvent<Object> sse(String name, Object data) {
        return ServerSentEvent.builder(data).event(name).build();
    }

    public record ChatRequest(@NotBlank @Size(max = 2000) String question) {
    }

    record TokenData(String text) {
    }

    record DoneData(List<Integer> sources) {
    }

    record ErrorData(String message) {
    }
}
