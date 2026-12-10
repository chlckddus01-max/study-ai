package com.studyai.backend.stats;

import com.studyai.backend.stats.GroupStats.Activity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 학습 현황 집계 쿼리. 새 테이블 없이 quiz_attempts·quiz_answers·chat_messages를 그때그때 집계한다.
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
                       GREATEST(a_sum.last_at, c_sum.last_at) AS last_at
                FROM group_members gm
                    JOIN users u ON u.id = gm.user_id
                    LEFT JOIN a_sum ON a_sum.user_id = u.id
                    LEFT JOIN c_sum ON c_sum.user_id = u.id
                WHERE gm.group_id = :groupId
                ORDER BY gm.joined_at, u.id
                """;
        // GREATEST는 NULL을 빼고 큰 값을 고른다 (PostgreSQL). 둘 다 NULL이면 NULL
        return jdbc.query(sql, new MapSqlParameterSource().addValue("groupId", groupId).addValue("since", since),
                (rs, i) -> new MemberRow(
                        rs.getLong("id"), rs.getString("nickname"), rs.getString("role"),
                        new Activity(rs.getLong("quizzes"), rs.getLong("attempts"), percent(rs, "avg_pct"),
                                rs.getLong("questions")),
                        new Activity(rs.getLong("quizzes_recent"), rs.getLong("attempts_recent"),
                                percent(rs, "avg_pct_recent"), rs.getLong("questions_recent")),
                        toLocal(rs.getTimestamp("last_at"))));
    }

    static Integer percent(ResultSet rs, String column) throws SQLException {
        double v = rs.getDouble(column);
        return rs.wasNull() ? null : (int) Math.round(v);
    }

    static LocalDateTime toLocal(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }
}
