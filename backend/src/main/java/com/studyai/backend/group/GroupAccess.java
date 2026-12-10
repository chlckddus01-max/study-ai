package com.studyai.backend.group;

import com.studyai.backend.common.ForbiddenException;
import com.studyai.backend.common.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** "이 사용자가 이 그룹의 멤버인가" 검사. 그룹 API와 문서 API가 같이 쓴다 */
@Component
@RequiredArgsConstructor
public class GroupAccess {

    public static final String NOT_MEMBER_MESSAGE = "접근 권한이 없어요";

    private final StudyGroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;

    /** 그룹이 없으면 404, 멤버가 아니면 403 */
    public GroupMember requireMember(Long groupId, Long userId) {
        return memberRepository.findWithGroup(groupId, userId)
                .orElseThrow(() -> groupRepository.existsById(groupId)
                        ? new ForbiddenException(NOT_MEMBER_MESSAGE)
                        : new NotFoundException("그룹을 찾을 수 없어요: " + groupId));
    }
}
