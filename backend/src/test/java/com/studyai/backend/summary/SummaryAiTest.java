package com.studyai.backend.summary;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** 진짜 AI 대신 정해진 답을 주는 가짜 ChatModel로, 프롬프트 구성과 JSON → 객체 변환을 확인한다. */
class SummaryAiTest {

    /** 받은 프롬프트를 기억해 두고, 미리 정한 글을 답으로 돌려주는 가짜 모델 */
    static class FakeChatModel implements ChatModel {
        final AtomicReference<String> lastPrompt = new AtomicReference<>();
        final String reply;

        FakeChatModel(String reply) {
            this.reply = reply;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            lastPrompt.set(prompt.getContents());
            return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
        }
    }

    @Test
    void finalSummaryIsParsedFromJsonEvenIfWrappedInCodeFence() {
        // Gemini는 JSON을 ```json … ``` 으로 감싸서 주기도 한다
        FakeChatModel model = new FakeChatModel("""
                ```json
                {"summary": ["첫째 문장", "둘째 문장", "셋째 문장"],
                 "concepts": [{"name": "프로세스", "description": "실행 중인 프로그램"}]}
                ```
                """);
        SummaryAi ai = new SummaryAi(ChatClient.create(model));

        // 본문에 { } 가 있어도 템플릿 오류 없이 그대로 전달돼야 한다
        SummaryAi.SummaryResult result = ai.summarizeFinal("int main() { return 0; } {notAVariable}", false);

        assertThat(result.summary()).containsExactly("첫째 문장", "둘째 문장", "셋째 문장");
        assertThat(result.concepts()).containsExactly(new KeyConcept("프로세스", "실행 중인 프로그램"));
        assertThat(model.lastPrompt.get())
                .contains("{notAVariable}", "int main() { return 0; }", "다음 문서 전체를 요약해라");
    }

    @Test
    void sectionPromptMentionsPageRange() {
        FakeChatModel model = new FakeChatModel("- 요점");
        SummaryAi ai = new SummaryAi(ChatClient.create(model));

        assertThat(ai.summarizeSection("본문 {x}", 3, 7)).isEqualTo("- 요점");
        assertThat(model.lastPrompt.get()).contains("3~7쪽", "본문 {x}");

        ai.summarizeSection("부분 요약들", 0, 0);
        assertThat(model.lastPrompt.get()).contains("여러 부분을 각각 요약한 것들").doesNotContain("0~0쪽");
    }
}
