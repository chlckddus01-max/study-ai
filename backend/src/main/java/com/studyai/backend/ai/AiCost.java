package com.studyai.backend.ai;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 요약·퀴즈 하나를 만드는 데 든 AI 비용. 요약(document_summaries)과 퀴즈(quizzes) 테이블에 같은 컬럼 4개로 들어간다.
 *
 * @Embeddable: 별도 테이블이 아니라, 이 클래스를 필드로 가진 엔티티의 테이블에 컬럼으로 펼쳐 저장된다.
 * 이 기록을 넣기 전에 만든 행은 값이 없으므로(null) 모두 Integer.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiCost {

    @Column(name = "ai_calls")
    private Integer aiCalls;          // AI 호출 횟수 (요약 map-reduce면 여러 번, 퀴즈 형식 오류로 다시 물으면 2번)

    @Column(name = "input_tokens")
    private Integer inputTokens;      // 보낸 토큰 합계 (공급자가 사용량을 안 주면 null)

    @Column(name = "output_tokens")
    private Integer outputTokens;     // 받은 토큰 합계

    @Column(name = "generation_ms")
    private Integer generationMs;     // 만드는 데 걸린 시간

    public static AiCost from(AiUsage usage) {
        AiCost cost = new AiCost();
        cost.aiCalls = usage.calls();
        cost.inputTokens = usage.inputTokens();
        cost.outputTokens = usage.outputTokens();
        cost.generationMs = usage.elapsedMs();
        return cost;
    }
}
