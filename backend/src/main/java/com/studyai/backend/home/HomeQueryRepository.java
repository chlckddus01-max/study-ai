package com.studyai.backend.home;

import com.studyai.backend.chat.ChatMessage;
import com.studyai.backend.chat.ChatRole;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * 메인 화면 조회 쿼리 모음. 엔티티를 그대로 돌려주지 않고, 화면에 필요한 값만 담은 record로 바로 받는다
 * ("SELECT new ..." → 엔티티 대신 생성자를 불러 객체를 만든다).
 * <p>
 * 문서(documents)·그룹·채팅은 연관 필드 없이 id 값으로만 이어져 있어서 "JOIN 엔티티 ON 조건"으로 직접 잇는다.
 * SQL의 JOIN ... ON과 같은 모양이다. 내 그룹이 아닌 문서는 "내가 멤버인 그룹 id 목록" 서브쿼리로 거른다.
 * <p>
 * Repository&lt;ChatMessage, Long&gt;: 기본 CRUD 메서드 없이 아래 쿼리만 쓰는 저장소 (타입 인자는 형식상 필요)
 */
public interface HomeQueryRepository extends Repository<ChatMessage, Long> {

    @Query("""
            SELECT new com.studyai.backend.home.RecentDocument(d.id, d.fileName, g.id, g.name, d.uploadedAt, d.status)
            FROM Document d JOIN StudyGroup g ON g.id = d.groupId
            WHERE d.groupId IN (SELECT m.group.id FROM GroupMember m WHERE m.user.id = :userId)
            ORDER BY d.uploadedAt DESC, d.id DESC
            """)
    List<RecentDocument> findRecentDocuments(@Param("userId") Long userId, Pageable pageable);

    @Query("""
            SELECT new com.studyai.backend.home.RecentQuestion(d.id, d.fileName, g.name, c.content, c.createdAt)
            FROM ChatMessage c
                JOIN Document d ON d.id = c.documentId
                JOIN StudyGroup g ON g.id = d.groupId
            WHERE c.userId = :userId AND c.role = :role
              AND d.groupId IN (SELECT m.group.id FROM GroupMember m WHERE m.user.id = :userId)
            ORDER BY c.id DESC
            """)
    List<RecentQuestion> findRecentQuestions(@Param("userId") Long userId, @Param("role") ChatRole role, Pageable pageable);
}
