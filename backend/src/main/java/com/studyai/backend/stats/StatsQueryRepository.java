package com.studyai.backend.stats;

import com.studyai.backend.stats.GroupStats.Activity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 학습 현황 집계 쿼리. 새 테이블 없이 quiz_attempts·quiz_answers(힌트 사용 포함)·chat_messages를 그때그때 집계한다.
 * 집계(COUNT, AVG, FILTER)는 JPQL보다 SQL이 읽기 쉬워서 JdbcTemplate을 쓴다 (MyBatis의 XML 쿼리와 비슷한 느낌).
 * NamedParameterJdbcTemplate: ? 대신 :groupId 같은 이름으로 값을 넣는다.
 */
@Repository
@RequiredArgsConstructor
public class StatsQueryRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** 멤버 한 줄의 집계 결과 (닉네임·역할 포함) */
    public record MemberRow(Long userId, String nickname, String role, Activity total, Activity recent,
                            LocalDateTime lastActivityAt) {
    }

    /**
     * 그룹 멤버별 집계. a = 이 그룹 문서의 퀴즈 제출, c = 이 그룹 문서에 한 질문.
     * FILTER (WHERE ...): 같은 묶음 안에서 조건에 맞는 줄만 따로 센다 → 전체와 최근 7일을 한 번에 구한다.
     */
    public List<MemberRow> memberStats(long groupId, LocalDateTime since) {
        String sql = """
                WITH a AS (
                    SELECT t.user_id, t.quiz_id, t.score, t.total, t.submitted_at
                    FROM quiz_attempts t
                        JOIN quizzes q ON q.id = t.quiz_id
                        JOIN documents d ON d.id = q.document_id
                    WHERE d.group_id = :groupId
                ), a_sum AS (
                    SELECT user_id,
                           COUNT(DISTINCT quiz_id) AS quizzes,
                           COUNT(*) AS attempts,
                           AVG(score * 100.0 / total) AS avg_pct,
                           COUNT(DISTINCT quiz_id) FILTER (WHERE submitted_at >= :since) AS quizzes_recent,
                           COUNT(*) FILTER (WHERE submitted_at >= :since) AS attempts_recent,
                           AVG(score * 100.0 / total) FILTER (WHERE submitted_at >= :since) AS avg_pct_recent,
                           MAX(submitted_at) AS last_at
                    FROM a GROUP BY user_id
                ), h_sum AS (
                    -- 힌트 사용률: 제출한 문제(quiz_answers 한 줄 = 문제 하나) 중 글 힌트나 50:50을 쓴 비율
                    SELECT t.user_id,
                           AVG(CASE WHEN qa.hint_used OR qa.fifty_fifty_used THEN 100.0 ELSE 0 END) AS help_pct,
                           AVG(CASE WHEN qa.hint_used OR qa.fifty_fifty_used THEN 100.0 ELSE 0 END)
                               FILTER (WHERE t.submitted_at >= :since) AS help_pct_recent
                    FROM quiz_answers qa
                        JOIN quiz_attempts t ON t.id = qa.attempt_id
                        JOIN quizzes q ON q.id = t.quiz_id
                        JOIN documents d ON d.id = q.document_id
                    WHERE d.group_id = :groupId
                    GROUP BY t.user_id
                ), c_sum AS (
                    SELECT m.user_id,
                           COUNT(*) AS questions,
                           COUNT(*) FILTER (WHERE m.created_at >= :since) AS questions_recent,
                           MAX(m.created_at) AS last_at
                    FROM chat_messages m JOIN documents d ON d.id = m.document_id
                    WHERE d.group_id = :groupId AND m.role = 'USER'
                    GROUP BY m.user_id
                )
                SELECT u.id, u.nickname, gm.role,
                       COALESCE(a_sum.quizzes, 0) AS quizzes, COALESCE(a_sum.attempts, 0) AS attempts, a_sum.avg_pct,
                       COALESCE(c_sum.questions, 0) AS questions,
                       COALESCE(a_sum.quizzes_recent, 0) AS quizzes_recent,
                       COALESCE(a_sum.attempts_recent, 0) AS attempts_recent, a_sum.avg_pct_recent,
                       COALESCE(c_sum.questions_recent, 0) AS questions_recent,
                       h_sum.help_pct, h_sum.help_pct_recent,
                       GREATEST(a_sum.last_at, c_sum.last_at) AS last_at
                FROM group_members gm
                    JOIN users u ON u.id = gm.user_id
                    LEFT JOIN a_sum ON a_sum.user_id = u.id
                    LEFT JOIN c_sum ON c_sum.user_id = u.id
                    LEFT JOIN h_sum ON h_sum.user_id = u.id
                WHERE gm.group_id = :groupId
                ORDER BY gm.joined_at, u.id
                """;
        // GREATEST는 NULL을 빼고 큰 값을 고른다 (PostgreSQL). 둘 다 NULL이면 NULL
        return jdbc.query(sql, new MapSqlParameterSource().addValue("groupId", groupId).addValue("since", since),
                (rs, i) -> new MemberRow(
                        rs.getLong("id"), rs.getString("nickname"), rs.getString("role"),
                        new Activity(rs.getLong("quizzes"), rs.getLong("attempts"), percent(rs, "avg_pct"),
                                rs.getLong("questions"), percent(rs, "help_pct")),
                        new Activity(rs.getLong("quizzes_recent"), rs.getLong("attempts_recent"),
                                percent(rs, "avg_pct_recent"), rs.getLong("questions_recent"),
                                percent(rs, "help_pct_recent")),
                        toLocal(rs.getTimestamp("last_at"))));
    }

    /**
     * 내 오답 (최근에 틀린 순, 최대 limit개). 지금도 멤버인 그룹의 문서만. groupId가 null이면 모든 그룹.
     * DISTINCT ON (문제 id): 같은 문제를 여러 번 틀렸으면 "가장 최근에 틀린 것" 한 줄만 남긴다 (PostgreSQL 문법).
     * 보기(jsonb 배열)는 jsonb_array_elements_text로 풀어 text[] 배열로 받는다.
     */
    public List<WrongAnswer> wrongAnswers(long userId, Long groupId, int limit) {
        String sql = """
                SELECT * FROM (
                    SELECT DISTINCT ON (qq.id)
                           qq.id AS question_id, q.id AS quiz_id, d.id AS document_id, d.file_name,
                           g.id AS group_id, g.name AS group_name, qq.question,
                           ARRAY(SELECT jsonb_array_elements_text(qq.options)) AS options,
                           qa.selected_index, qq.answer_index, qq.explanation, qq.source_page, t.submitted_at
                    FROM quiz_answers qa
                        JOIN quiz_attempts t ON t.id = qa.attempt_id
                        JOIN quiz_questions qq ON qq.id = qa.question_id
                        JOIN quizzes q ON q.id = qq.quiz_id
                        JOIN documents d ON d.id = q.document_id
                        JOIN study_groups g ON g.id = d.group_id
                        JOIN group_members gm ON gm.group_id = d.group_id AND gm.user_id = :userId
                    WHERE t.user_id = :userId AND qa.correct = false
                      AND (CAST(:groupId AS BIGINT) IS NULL OR d.group_id = :groupId)
                    ORDER BY qq.id, t.submitted_at DESC, t.id DESC
                ) latest
                ORDER BY submitted_at DESC, question_id
                LIMIT :limit
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId).addValue("groupId", groupId).addValue("limit", limit);
        return jdbc.query(sql, params, (rs, i) -> new WrongAnswer(
                rs.getLong("question_id"), rs.getLong("quiz_id"), rs.getLong("document_id"), rs.getString("file_name"),
                rs.getLong("group_id"), rs.getString("group_name"), rs.getString("question"),
                Arrays.asList((String[]) rs.getArray("options").getArray()),
                (Integer) rs.getObject("selected_index"), rs.getInt("answer_index"), rs.getString("explanation"),
                rs.getInt("source_page"), toLocal(rs.getTimestamp("submitted_at"))));
    }

    /** since 이후 내 퀴즈 제출·질문 요약 (모든 그룹) */
    public WeeklySummary weekly(long userId, LocalDateTime since, LocalDate weekStart) {
        String sql = """
                SELECT COUNT(DISTINCT t.quiz_id) AS quizzes, COUNT(*) AS attempts,
                       AVG(t.score * 100.0 / t.total) AS avg_pct,
                       COALESCE(SUM(t.total - t.score), 0) AS wrong,
                       (SELECT COUNT(*) FROM chat_messages m
                        WHERE m.user_id = :userId AND m.role = 'USER' AND m.created_at >= :since) AS questions
                FROM quiz_attempts t
                WHERE t.user_id = :userId AND t.submitted_at >= :since
                """;
        return jdbc.queryForObject(sql, new MapSqlParameterSource().addValue("userId", userId).addValue("since", since),
                (rs, i) -> new WeeklySummary(weekStart, rs.getLong("quizzes"), rs.getLong("attempts"),
                        percent(rs, "avg_pct"), rs.getLong("wrong"), rs.getLong("questions")));
    }

    static Integer percent(ResultSet rs, String column) throws SQLException {
        double v = rs.getDouble(column);
        return rs.wasNull() ? null : (int) Math.round(v);
    }

    static LocalDateTime toLocal(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }
}
