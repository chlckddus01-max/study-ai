package com.studyai.backend.ai;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

/**
 * 요약·퀴즈 하나를 만드는 동안 AI를 몇 번 불렀고 토큰을 얼마나 썼는지 모으는 집계기.
 *
 * 사용법 (서비스):
 *   try (AiUsage usage = AiUsage.start()) {
 *       ... SummaryAi / QuizAi 호출 (각 호출이 AiUsage.record(응답)으로 여기에 더한다)
 *       저장할 때 usage.calls(), usage.inputTokens() ... 를 함께 저장
 *   }
 *
 * ThreadLocal: 스레드마다 따로 갖는 변수. 요청 하나는 스레드 하나에서 처리되므로
 * 동시에 다른 사람이 요약을 만들어도 숫자가 섞이지 않는다. Ai 클래스의 메서드 모양(반환 타입)을 바꾸지 않고
 * 사용량만 옆으로 전달하려고 썼다. start() 없이 호출되면(예: 채팅) 기록하지 않는다.
 */
public final class AiUsage implements AutoCloseable {

    private static final ThreadLocal<AiUsage> CURRENT = new ThreadLocal<>();

    private final long startedAt = System.currentTimeMillis();
    private int calls;
    private long inputTokens;
    private long outputTokens;
    private boolean tokensMissing; // 공급자가 사용량을 안 준 응답이 하나라도 있으면 토큰 합계는 믿을 수 없다

    private AiUsage() {
    }

    public static AiUsage start() {
        AiUsage usage = new AiUsage();
        CURRENT.set(usage);
        return usage;
    }

    /** AI 응답 하나를 현재 집계에 더한다 (Ai 클래스에서 호출) */
    public static void record(ChatResponse response) {
        AiUsage usage = CURRENT.get();
        if (usage == null) {
            return;
        }
        usage.calls++;
        Usage u = response == null || response.getMetadata() == null ? null : response.getMetadata().getUsage();
        Integer in = u == null ? null : u.getPromptTokens();
        Integer out = u == null ? null : u.getCompletionTokens();
        if (in == null || out == null || in + out == 0) {
            usage.tokensMissing = true;
            return;
        }
        usage.inputTokens += in;
        usage.outputTokens += out;
    }

    public int calls() {
        return calls;
    }

    /** 토큰 수. 알 수 없으면 null */
    public Integer inputTokens() {
        return tokensMissing ? null : (int) inputTokens;
    }

    public Integer outputTokens() {
        return tokensMissing ? null : (int) outputTokens;
    }

    public int elapsedMs() {
        return (int) (System.currentTimeMillis() - startedAt);
    }

    @Override
    public void close() {
        CURRENT.remove(); // 스레드는 재사용되므로(스레드 풀) 꼭 지운다
    }
}
