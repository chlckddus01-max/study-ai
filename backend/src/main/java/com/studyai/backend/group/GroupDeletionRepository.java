package com.studyai.backend.group;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 그룹 하나와 그 안의 모든 데이터를 지운다. 호출하는 쪽(GroupService.delete)의 트랜잭션 안에서 실행된다.
 *
 * JPA로 엔티티를 하나씩 읽어 지우면 문서·조각·문제가 많을 때 DELETE가 수천 번 나가므로, 표마다 DELETE 한 번씩 SQL로 지운다.
 * 순서가 중요하다: 다른 표가 가리키는(FK) 행을 먼저 지우면 DB가 거부한다. 그래서 "가리키는 쪽 → 가리켜지는 쪽" 순서.
 *   quiz_hint_requests → quiz_answers → quiz_attempts·quiz_questions → quizzes → chat_messages
 *   → document_summaries·document_chunks·document_pages·document_files → documents → group_members → study_groups
 * (quiz_hint_requests의 id들, quizzes.document_id, chat_messages.document_id, documents.group_id는 FK가 없지만 남으면 쓰레기 데이터가 되므로 같이 지운다)
 */
@Repository
@RequiredArgsConstructor
public class GroupDeletionRepository {

    // 이 그룹의 문서 id들 / 이 그룹 문서의 퀴즈 id들 (아래 DELETE들의 조건으로 쓴다)
    private static final String DOCS = "SELECT id FROM documents WHERE group_id = :groupId";
    private static final String QUIZZES = "SELECT id FROM quizzes WHERE document_id IN (" + DOCS + ")";

    /** 표 이름 → 지울 행 조건. LinkedHashMap이라 넣은 순서대로 실행된다 */
    private static final Map<String, String> DELETES = new LinkedHashMap<>();

    static {
        DELETES.put("quiz_hint_requests", "question_id IN (SELECT id FROM quiz_questions WHERE quiz_id IN (" + QUIZZES + "))");
        DELETES.put("quiz_answers", "attempt_id IN (SELECT id FROM quiz_attempts WHERE quiz_id IN (" + QUIZZES + "))");
        DELETES.put("quiz_attempts", "quiz_id IN (" + QUIZZES + ")");
        DELETES.put("quiz_questions", "quiz_id IN (" + QUIZZES + ")");
        DELETES.put("quizzes", "document_id IN (" + DOCS + ")");
        DELETES.put("chat_messages", "document_id IN (" + DOCS + ")");
        DELETES.put("document_summaries", "document_id IN (" + DOCS + ")");
        DELETES.put("document_chunks", "document_id IN (" + DOCS + ")");
        DELETES.put("document_pages", "document_id IN (" + DOCS + ")");
        DELETES.put("document_files", "document_id IN (" + DOCS + ")");
        DELETES.put("documents", "group_id = :groupId");
        DELETES.put("group_members", "group_id = :groupId");
        DELETES.put("study_groups", "id = :groupId");
    }

    private final NamedParameterJdbcTemplate jdbc;

    /** @return 표마다 지운 행 수 (로그용) */
    public Map<String, Integer> deleteGroupAndContents(long groupId) {
        MapSqlParameterSource params = new MapSqlParameterSource("groupId", groupId);
        Map<String, Integer> deleted = new LinkedHashMap<>();
        DELETES.forEach((table, where) -> deleted.put(table, jdbc.update("DELETE FROM " + table + " WHERE " + where, params)));
        return deleted;
    }
}
