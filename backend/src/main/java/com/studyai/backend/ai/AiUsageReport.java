package com.studyai.backend.ai;

/**
 * GET /api/admin/ai-usage 응답. 요약과 퀴즈 각각 "만들 때 쓴 AI 비용"과 "재사용으로 아낀 비용".
 */
public record AiUsageReport(Feature summary, Feature quiz) {

    /**
     * @param generated       만든 개수 (= AI로 생성한 횟수)
     * @param measured        그중 비용이 기록된 개수 (기록 도입 전에 만든 것은 빠진다)
     * @param aiCalls         생성에 쓴 AI 호출 합계 (measured 기준)
     * @param inputTokens     생성에 쓴 입력 토큰 합계
     * @param outputTokens    생성에 쓴 출력 토큰 합계
     * @param avgGenerationMs 생성 1번 평균 시간
     * @param reused          AI 없이 저장된 결과를 쓴 횟수.
     *                        요약: 저장된 요약을 돌려준 횟수 / 퀴즈: 퀴즈마다 첫 풀이를 뺀 나머지 풀이 수
     * @param savedCalls      재사용으로 아낀 AI 호출 수 = Σ (재사용 횟수 × 그 결과를 만들 때 든 호출 수), measured 기준
     * @param savedTokens     재사용으로 아낀 토큰 수 (같은 방식)
     */
    public record Feature(long generated, long measured, long aiCalls, long inputTokens, long outputTokens,
                          Long avgGenerationMs, long reused, long savedCalls, long savedTokens) {
    }
}
