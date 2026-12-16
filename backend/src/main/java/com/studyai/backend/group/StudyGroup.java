package com.studyai.backend.group;

import com.studyai.backend.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 스터디 그룹. → study_groups 테이블. 다른 사람은 초대 코드(invite_code)로 참여한다 */
@Entity
@Table(name = "study_groups")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(length = 200)
    private String description;

    @Column(nullable = false, unique = true, length = 8)
    private String inviteCode;

    // 그룹을 만든 사람. owner_id 컬럼(FK → users.id). LAZY: 그룹을 읽을 때 사용자까지 바로 읽지 않는다
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public static StudyGroup create(String name, String description, String inviteCode, User owner) {
        StudyGroup group = new StudyGroup();
        group.name = name;
        group.description = description;
        group.inviteCode = inviteCode;
        group.owner = owner;
        group.createdAt = LocalDateTime.now();
        return group;
    }

    /** 초대 코드 재발급. 이전 코드는 바로 쓸 수 없게 된다 (코드는 그룹당 하나라서 덮어쓰면 끝) */
    public void changeInviteCode(String inviteCode) {
        this.inviteCode = inviteCode;
    }

    /** 방장 넘기기. 역할(group_members.role)과 함께 owner_id도 바꿔 둔다 (데모 그룹을 owner_id로 찾기 때문) */
    public void changeOwner(User owner) {
        this.owner = owner;
    }
}
