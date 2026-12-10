package com.studyai.backend.group;

import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GroupService {

    private static final int MAX_CODE_ATTEMPTS = 10;

    private final StudyGroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final DocumentRepository documentRepository;
    private final InviteCodeGenerator codeGenerator;
    private final GroupAccess groupAccess;

    /** 그룹 생성 + 만든 사람을 OWNER로 등록. 둘 중 하나만 저장되면 안 되므로 한 트랜잭션 */
    @Transactional
    public GroupResponses.GroupDetail create(Long userId, String name, String description) {
        // getReferenceById: SELECT 없이 "id만 가진 대리 객체". FK 값만 필요할 때 쓴다
        User owner = userRepository.getReferenceById(userId);
        StudyGroup group = groupRepository.save(StudyGroup.create(name.strip(), blankToNull(description),
                newInviteCode(), owner));
        memberRepository.save(GroupMember.of(group, owner, GroupRole.OWNER));
        return detail(group.getId(), userId);
    }

    @Transactional(readOnly = true)
    public List<GroupResponses.GroupSummary> myGroups(Long userId) {
        List<GroupMember> memberships = memberRepository.findMyMemberships(userId); // SQL 1번 (그룹 포함)
        List<Long> groupIds = memberships.stream().map(m -> m.getGroup().getId()).toList();
        if (groupIds.isEmpty()) {
            return List.of();
        }
        // 그룹마다 COUNT를 따로 부르지 않고 GROUP BY 한 번씩으로 (SQL 2번)
        Map<Long, Long> memberCounts = toMap(memberRepository.countByGroupIds(groupIds));
        Map<Long, Long> documentCounts = toMap(documentRepository.countByGroupIds(groupIds));
        return memberships.stream()
                .map(m -> {
                    StudyGroup g = m.getGroup();
                    return new GroupResponses.GroupSummary(g.getId(), g.getName(), g.getDescription(), m.getRole(),
                            memberCounts.getOrDefault(g.getId(), 0L), documentCounts.getOrDefault(g.getId(), 0L));
                })
                .toList();
    }

    /** 그룹 상세. 멤버만 (아니면 403) */
    @Transactional(readOnly = true)
    public GroupResponses.GroupDetail detail(Long groupId, Long userId) {
        GroupMember me = groupAccess.requireMember(groupId, userId);
        StudyGroup group = me.getGroup();
        List<GroupResponses.Member> members = memberRepository.findMembersWithUser(groupId).stream()
                .map(GroupResponses.Member::from)
                .toList();
        return new GroupResponses.GroupDetail(group.getId(), group.getName(), group.getDescription(),
                group.getInviteCode(), me.getRole(), members.size(), documentRepository.countByGroupId(groupId),
                members);
    }

    /**
     * 초대 코드로 참여. 이미 멤버면 그대로 성공.
     * 트랜잭션으로 묶지 않은 이유: 같은 사람이 거의 동시에 두 번 누르면 unique 제약 위반이 나는데,
     * 트랜잭션 안에서 이 예외가 나면 트랜잭션 전체가 실패로 표시되어 "이미 멤버 → 성공" 처리를 할 수 없다.
     */
    public GroupResponses.GroupDetail join(Long userId, String inviteCode) {
        StudyGroup group = groupRepository.findByInviteCode(inviteCode.strip().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new NotFoundException("초대 코드를 찾을 수 없어요. 코드를 다시 확인해 주세요"));
        if (!memberRepository.existsByGroupIdAndUserId(group.getId(), userId)) {
            try {
                memberRepository.saveAndFlush(GroupMember.of(group, userRepository.getReferenceById(userId),
                        GroupRole.MEMBER));
            } catch (DataIntegrityViolationException alreadyJoined) {
                // 동시에 들어온 다른 요청이 먼저 저장함 → 이미 멤버
            }
        }
        return detail(group.getId(), userId);
    }

    /** 데모 데이터 초기화에서도 쓴다 */
    public String newInviteCode() {
        for (int i = 0; i < MAX_CODE_ATTEMPTS; i++) {
            String code = codeGenerator.generate();
            if (!groupRepository.existsByInviteCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("초대 코드를 만들지 못했어요");
    }

    private static Map<Long, Long> toMap(List<GroupCount> counts) {
        return counts.stream().collect(Collectors.toMap(GroupCount::groupId, GroupCount::count));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
