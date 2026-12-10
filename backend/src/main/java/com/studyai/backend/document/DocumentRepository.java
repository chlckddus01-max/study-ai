package com.studyai.backend.document;

import com.studyai.backend.group.GroupCount;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

// 인터페이스만 선언하면 Spring Data JPA가 구현체(save, findById, findAll …)를 자동으로 만든다.
public interface DocumentRepository extends JpaRepository<Document, Long> {

    // 메서드 이름을 해석해서 SQL을 만든다: WHERE group_id = ? ORDER BY uploaded_at DESC, id DESC
    List<Document> findByGroupIdOrderByUploadedAtDescIdDesc(Long groupId);

    List<Document> findByStatus(DocumentStatus status);

    /** 그룹별 문서 수를 한 번에 (내 그룹 목록 화면용) */
    @Query("SELECT new com.studyai.backend.group.GroupCount(d.groupId, COUNT(d)) "
            + "FROM Document d WHERE d.groupId IN :groupIds GROUP BY d.groupId")
    List<GroupCount> countByGroupIds(@Param("groupIds") Collection<Long> groupIds);

    long countByGroupId(Long groupId);

    /**
     * 존재하지 않는 그룹을 가리키는 문서 = 로그인 기능 전에 groupId=1로 올린 문서.
     * Document는 groupId를 객체가 아닌 숫자로 갖고 있어서, 연관관계 대신 서브쿼리로 비교한다
     */
    @Query("SELECT d.id FROM Document d WHERE d.groupId NOT IN (SELECT g.id FROM StudyGroup g)")
    List<Long> findIdsWithoutExistingGroup();

    @Modifying
    @Query("UPDATE Document d SET d.userId = :userId, d.groupId = :groupId WHERE d.id IN :ids")
    int moveToGroup(@Param("ids") Collection<Long> ids, @Param("userId") Long userId, @Param("groupId") Long groupId);

    /** 다른 스레드가 바꾼 상태를 덮어쓰지 않도록 progress만 갱신한다 */
    @Modifying
    @Transactional
    @Query("UPDATE Document d SET d.progress = :progress WHERE d.id = :id AND d.status = com.studyai.backend.document.DocumentStatus.PROCESSING")
    int updateProgress(@Param("id") Long id, @Param("progress") int progress);
}
