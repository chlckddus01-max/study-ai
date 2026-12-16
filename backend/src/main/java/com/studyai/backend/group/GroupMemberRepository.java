package com.studyai.backend.group;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GroupMemberRepository extends JpaRepository<GroupMember, Long> {

    /** 멤버십 + 그룹을 한 번에. 트랜잭션 밖에서도 group 이름 등을 꺼내 쓸 수 있게 JOIN FETCH */
    @Query("SELECT m FROM GroupMember m JOIN FETCH m.group WHERE m.group.id = :groupId AND m.user.id = :userId")
    Optional<GroupMember> findWithGroup(@Param("groupId") Long groupId, @Param("userId") Long userId);

    // 메서드 이름 방식: GroupId → group.id(group_id 컬럼). 연관 객체의 필드를 이어 쓸 수 있다

    boolean existsByGroupIdAndUserId(Long groupId, Long userId);

    long countByGroupId(Long groupId);

    /**
     * 내가 속한 그룹들. JOIN FETCH: 멤버십을 읽으면서 그룹까지 한 번의 SQL로 가져온다.
     * (그냥 JOIN이면 그룹을 꺼낼 때마다 SELECT가 한 번씩 더 나간다 = N+1 문제)
     */
    @Query("SELECT m FROM GroupMember m JOIN FETCH m.group WHERE m.user.id = :userId ORDER BY m.joinedAt, m.id")
    List<GroupMember> findMyMemberships(@Param("userId") Long userId);

    /** 그룹 멤버 목록 (닉네임을 보여 줘야 해서 사용자까지 함께) */
    @Query("SELECT m FROM GroupMember m JOIN FETCH m.user WHERE m.group.id = :groupId ORDER BY m.joinedAt, m.id")
    List<GroupMember> findMembersWithUser(@Param("groupId") Long groupId);

    /** 그룹별 멤버 수를 한 번에: SELECT group_id, COUNT(*) ... GROUP BY group_id */
    @Query("SELECT new com.studyai.backend.group.GroupCount(m.group.id, COUNT(m)) "
            + "FROM GroupMember m WHERE m.group.id IN :groupIds GROUP BY m.group.id")
    List<GroupCount> countByGroupIds(@Param("groupIds") Collection<Long> groupIds);
}
