package com.studyai.backend.ai;

import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** LLM 연결 확인용 엔드포인트. GET /api/ai/test?q=질문 */
@Validated
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiTestController {

    private final ChatClient chatClient;

    @GetMapping("/test")
    public AiTestResponse test(@RequestParam @NotBlank String q) {
        String answer = chatClient.prompt()
                .user(q)
                .call()
                .content();
        return new AiTestResponse(q, answer);
    }

    public record AiTestResponse(String question, String answer) {
    }
}
