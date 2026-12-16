package com.studyai.backend.group;

import com.studyai.backend.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * "누가 어느 그룹에 어떤 역할로 속해 있나". → group_members 테이블.
 * 사용자 ↔ 그룹은 다대다(한 사람이 여러 그룹, 한 그룹에 여러 사람)라서 가운데에 이 연결 테이블을 둔다.
 * 같은 사람이 같은 그룹에 두 번 들어가지 않도록 (group_id, user_id)에 unique 제약을 건다.
 */
@Entity
@Table(name = "group_members",
        uniqueConstraints = @UniqueConstraint(name = "uk_group_members_group_user", columnNames = {"group_id", "user_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudyGroup group;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private GroupRole role;

    @Column(nullable = false)
    private LocalDateTime joinedAt;

    public static GroupMember of(StudyGroup group, User user, GroupRole role) {
        GroupMember member = new GroupMember();
        member.group = group;
        member.user = user;
        member.role = role;
        member.joinedAt = LocalDateTime.now();
        return member;
    }

    public void changeRole(GroupRole role) {
        this.role = role;
    }
}
