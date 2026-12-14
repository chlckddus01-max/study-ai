package com.studyai.backend.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * AI 비용과 재사용 집계. 학습 현황(StatsQueryRepository)처럼 새 테이블 없이 기존 테이블을 그때그때 SUM 한다.
 * - 요약: document_summaries의 비용 컬럼 + reuse_count
 * - 퀴즈: quizzes의 비용 컬럼 + quiz_attempts 개수 (퀴즈를 한 번 만들어 여러 번·여러 명이 푼다)
 *
 * NULL 처리: 비용 기록 전에 만든 행은 ai_calls가 NULL이다. SUM은 NULL을 건너뛰고, 곱셈에 NULL이 섞이면 결과가 NULL이라
 * "아낀 호출 수"도 비용이 기록된 행만 더해진다. 행이 하나도 없으면 SUM이 NULL이므로 COALESCE(…, 0).
 */
@Repository
@RequiredArgsConstructor
public class AiUsageQueryRepository {

    private final JdbcTemplate jdbc;

    public AiUsageReport.Feature summaryUsage() {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS generated,
                       COUNT(ai_calls) AS measured,
                       COALESCE(SUM(ai_calls), 0) AS ai_calls,
                       COALESCE(SUM(input_tokens), 0) AS input_tokens,
                       COALESCE(SUM(output_tokens), 0) AS output_tokens,
                       ROUND(AVG(generation_ms)) AS avg_ms,
                       COALESCE(SUM(reuse_count), 0) AS reused,
                       COALESCE(SUM(reuse_count * ai_calls), 0) AS saved_calls,
                       COALESCE(SUM(reuse_count * (input_tokens + output_tokens)), 0) AS saved_tokens
                FROM document_summaries
                """, (rs, i) -> toFeature(rs));
    }

    public AiUsageReport.Feature quizUsage() {
        // reuse: 퀴즈마다 (풀이 수 - 1). 첫 풀이는 만든 비용에 대한 몫으로 치고, 그 뒤 풀이부터 "다시 만들지 않고 쓴 것"
        return jdbc.queryForObject("""
                WITH q AS (
                    SELECT qz.ai_calls, qz.input_tokens, qz.output_tokens, qz.generation_ms,
                           GREATEST((SELECT COUNT(*) FROM quiz_attempts a WHERE a.quiz_id = qz.id) - 1, 0) AS reuse
                    FROM quizzes qz
                )
                SELECT COUNT(*) AS generated,
                       COUNT(ai_calls) AS measured,
                       COALESCE(SUM(ai_calls), 0) AS ai_calls,
                       COALESCE(SUM(input_tokens), 0) AS input_tokens,
                       COALESCE(SUM(output_tokens), 0) AS output_tokens,
                       ROUND(AVG(generation_ms)) AS avg_ms,
                       COALESCE(SUM(reuse), 0) AS reused,
                       COALESCE(SUM(reuse * ai_calls), 0) AS saved_calls,
                       COALESCE(SUM(reuse * (input_tokens + output_tokens)), 0) AS saved_tokens
                FROM q
                """, (rs, i) -> toFeature(rs));
    }

    private static AiUsageReport.Feature toFeature(ResultSet rs) throws SQLException {
        long avg = rs.getLong("avg_ms");
        Long avgMs = rs.wasNull() ? null : avg; // 기록된 행이 없으면 평균이 NULL
        return new AiUsageReport.Feature(rs.getLong("generated"), rs.getLong("measured"), rs.getLong("ai_calls"),
                rs.getLong("input_tokens"), rs.getLong("output_tokens"), avgMs, rs.getLong("reused"),
                rs.getLong("saved_calls"), rs.getLong("saved_tokens"));
    }
}
