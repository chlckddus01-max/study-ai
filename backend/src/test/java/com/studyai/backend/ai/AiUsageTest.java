package com.studyai.backend.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiUsageTest {

    static ChatResponse response(Integer in, Integer out) {
        ChatResponseMetadata metadata = in == null
                ? ChatResponseMetadata.builder().build()
                : ChatResponseMetadata.builder().usage(new DefaultUsage(in, out)).build();
        return new ChatResponse(List.of(new Generation(new AssistantMessage("ok"))), metadata);
    }

    @Test
    void sumsCallsAndTokensInsideStartBlock() {
        try (AiUsage usage = AiUsage.start()) {
            AiUsage.record(response(1000, 200));
            AiUsage.record(response(500, 50));
            assertThat(usage.calls()).isEqualTo(2);
            assertThat(usage.inputTokens()).isEqualTo(1500);
            assertThat(usage.outputTokens()).isEqualTo(250);
        }
    }

    @Test
    void tokensAreUnknownIfAnyResponseHasNoUsage() {
        try (AiUsage usage = AiUsage.start()) {
            AiUsage.record(response(1000, 200));
            AiUsage.record(response(null, null));
            assertThat(usage.calls()).isEqualTo(2);
            assertThat(usage.inputTokens()).isNull();
            assertThat(usage.outputTokens()).isNull();
        }
    }

    @Test
    void recordOutsideStartBlockIsIgnored() {
        AiUsage.record(response(1000, 200)); // 예외 없이 무시 (예: 채팅)
        try (AiUsage usage = AiUsage.start()) {
            assertThat(usage.calls()).isZero();
        }
        try (AiUsage ignored = AiUsage.start()) {
            // 새로 시작하면 이전 집계와 섞이지 않는다
        }
        AiUsage.record(response(1, 1)); // close() 뒤에도 무시
    }
}
