package com.studyai.backend.notification;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** 알림 받을 사람·문구에 필요한 값만 짧은 SQL로 읽는다 (엔티티를 통째로 읽지 않음) */
@Repository
class NotificationRecipients {

    private final JdbcTemplate jdbc;

    NotificationRecipients(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record DocumentInfo(long id, String fileName, long uploaderId, Long groupId) {
    }

    record QuizInfo(long id, long documentId, String fileName, Long groupId) {
    }

    /** 그룹 멤버 중 exceptUserId(행동한 사람)를 뺀 사람들 */
    List<Long> membersExcept(long groupId, long exceptUserId) {
        return jdbc.queryForList("SELECT user_id FROM group_members WHERE group_id = ? AND user_id <> ? ORDER BY user_id",
                Long.class, groupId, exceptUserId);
    }

    Optional<Long> owner(long groupId) {
        return jdbc.queryForList("SELECT user_id FROM group_members WHERE group_id = ? AND role = 'OWNER'",
                Long.class, groupId).stream().findFirst();
    }

    Optional<String> groupName(long groupId) {
        return jdbc.queryForList("SELECT name FROM study_groups WHERE id = ?", String.class, groupId).stream().findFirst();
    }

    Optional<String> nickname(long userId) {
        return jdbc.queryForList("SELECT nickname FROM users WHERE id = ?", String.class, userId).stream().findFirst();
    }

    Optional<DocumentInfo> document(long documentId) {
        return jdbc.query("SELECT id, file_name, user_id, group_id FROM documents WHERE id = ?",
                (rs, i) -> new DocumentInfo(rs.getLong("id"), rs.getString("file_name"), rs.getLong("user_id"),
                        rs.getObject("group_id", Long.class)),
                documentId).stream().findFirst();
    }
}
