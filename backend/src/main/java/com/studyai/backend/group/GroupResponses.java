package com.studyai.backend.group;

import java.time.LocalDateTime;
import java.util.List;

/** 그룹 API 응답 모양들 */
public final class GroupResponses {

    private GroupResponses() {
    }

    /** 내 그룹 목록의 한 줄 */
    public record GroupSummary(Long id, String name, String description, GroupRole myRole,
                               long memberCount, long documentCount) {
    }

    /** 그룹 상세: 초대 코드와 멤버 목록 포함 (멤버만 볼 수 있음) */
    public record GroupDetail(Long id, String name, String description, String inviteCode, GroupRole myRole,
                              long memberCount, long documentCount, List<Member> members) {
    }

    public record Member(Long userId, String nickname, GroupRole role, LocalDateTime joinedAt) {

        static Member from(GroupMember m) {
            return new Member(m.getUser().getId(), m.getUser().getNickname(), m.getRole(), m.getJoinedAt());
        }
    }
}
