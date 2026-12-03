package com.studyai.backend.ai;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /**
     * 자동 구성된 ChatModel(OpenAI 스타터 → 현재는 Gemini 호환 엔드포인트) 위에 ChatClient를 하나 만든다.
     * 컨트롤러/서비스는 ChatClient만 의존하므로 공급자가 바뀌어도 코드는 그대로다.
     */
    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder.build();
    }
}
