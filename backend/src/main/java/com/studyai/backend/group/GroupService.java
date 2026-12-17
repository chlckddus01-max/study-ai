package com.studyai.backend.group;

import com.studyai.backend.common.ConflictException;
import com.studyai.backend.common.ForbiddenException;
import com.studyai.backend.common.InvalidRequestException;
import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import com.studyai.backend.notification.NotificationEvents.MemberJoined;
import com.studyai.backend.notification.NotificationEvents.MemberRemoved;
import com.studyai.backend.notification.NotificationEvents.OwnerAssigned;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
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
    private final DemoGroupPolicy demoGroupPolicy;
    private final GroupDeletionRepository deletionRepository;
    private final ApplicationEventPublisher events; // 알림 이벤트 (트랜잭션이 커밋된 뒤에 처리된다)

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
                events.publishEvent(new MemberJoined(group.getId(), userId)); // 새로 들어왔을 때만 방장에게
            } catch (DataIntegrityViolationException alreadyJoined) {
                // 동시에 들어온 다른 요청이 먼저 저장함 → 이미 멤버
            }
        }
        return detail(group.getId(), userId);
    }

    // ── 나가기·관리 ──

    /**
     * 그룹 나가기. 일반 멤버는 바로 나가고, 올린 문서·풀이 기록은 그룹에 남는다.
     * 방장은 그룹을 맡을 사람이 있어야 하므로 먼저 넘기게 하고(409), 혼자면 그룹 삭제를 안내한다(409).
     */
    @Transactional
    public void leave(Long groupId, Long userId) {
        GroupMember me = groupAccess.requireMember(groupId, userId);
        demoGroupPolicy.requireNotDemoGroup(groupId, userId);
        if (me.getRole() == GroupRole.OWNER) {
            throw new ConflictException(memberRepository.countByGroupId(groupId) > 1
                    ? "방장을 다른 멤버에게 넘긴 뒤 나갈 수 있어요"
                    : "그룹 삭제를 이용해 주세요");
        }
        memberRepository.delete(me);
    }

    /** 방장 넘기기 (방장만). 나는 MEMBER가 되고, 대상(현재 멤버)이 OWNER가 된다 */
    @Transactional
    public GroupResponses.GroupDetail transferOwner(Long groupId, Long userId, Long targetUserId) {
        GroupMember me = requireOwner(groupId, userId);
        demoGroupPolicy.requireNotDemoGroup(groupId, userId);
        if (targetUserId.equals(userId)) {
            throw new InvalidRequestException("이미 방장이에요");
        }
        GroupMember target = memberRepository.findWithGroup(groupId, targetUserId)
                .orElseThrow(() -> new InvalidRequestException("이 그룹의 멤버에게만 방장을 넘길 수 있어요"));
        me.changeRole(GroupRole.MEMBER);
        target.changeRole(GroupRole.OWNER);
        me.getGroup().changeOwner(userRepository.getReferenceById(targetUserId));
        events.publishEvent(new OwnerAssigned(groupId, targetUserId, userId)); // 커밋된 뒤에 새 방장에게 알림
        // @Transactional 안에서 엔티티 값을 바꾸면 끝날 때 UPDATE가 나간다 (변경 감지). save를 부르지 않아도 된다
        return detail(groupId, userId);
    }

    /**
     * 멤버 내보내기 (방장만, 자기 자신은 불가).
     * 내보낸 사람이 알고 있는 초대 코드로 다시 들어오지 못하게 초대 코드도 함께 새로 만든다.
     * (차단 목록 테이블을 따로 두지 않는 방법. 다른 사람을 초대하려면 새 코드를 다시 알려 줘야 한다)
     */
    @Transactional
    public GroupResponses.GroupDetail removeMember(Long groupId, Long userId, Long targetUserId) {
        GroupMember me = requireOwner(groupId, userId);
        if (targetUserId.equals(userId)) {
            throw new InvalidRequestException("자기 자신은 내보낼 수 없어요. 그룹 나가기를 이용해 주세요");
        }
        GroupMember target = memberRepository.findWithGroup(groupId, targetUserId)
                .orElseThrow(() -> new NotFoundException("이 그룹의 멤버가 아니에요"));
        memberRepository.delete(target);
        me.getGroup().changeInviteCode(newInviteCode());
        events.publishEvent(new MemberRemoved(groupId, targetUserId, userId)); // 커밋된 뒤에 내보낸 사람에게 알림
        return detail(groupId, userId);
    }

    /** 초대 코드 재발급 (방장만). 이전 코드로는 바로 참여할 수 없다 */
    @Transactional
    public GroupResponses.GroupDetail reissueInviteCode(Long groupId, Long userId) {
        GroupMember me = requireOwner(groupId, userId);
        me.getGroup().changeInviteCode(newInviteCode());
        return detail(groupId, userId);
    }

    /**
     * 그룹 삭제 (방장만). 실수로 지우지 않게 그룹 이름을 정확히 입력해야 한다.
     * 문서·원본 파일·페이지·조각·요약·퀴즈(문제·풀이·답)·채팅 기록·멤버를 한 트랜잭션으로 지운다.
     * 중간에 하나라도 실패하면 전부 취소된다 (일부만 지워진 그룹이 남지 않는다).
     */
    @Transactional
    public void delete(Long groupId, Long userId, String confirmName) {
        GroupMember me = requireOwner(groupId, userId);
        demoGroupPolicy.requireNotDemoGroup(groupId, userId);
        String name = me.getGroup().getName();
        if (confirmName == null || !confirmName.strip().equals(name)) {
            throw new InvalidRequestException("그룹 이름이 일치하지 않아요");
        }
        var deleted = deletionRepository.deleteGroupAndContents(groupId);
        log.info("그룹 삭제 groupId={} by userId={}: {}", groupId, userId, deleted);
    }

    /** 멤버가 아니면 403(그룹이 없으면 404), 방장이 아니면 403 */
    private GroupMember requireOwner(Long groupId, Long userId) {
        GroupMember me = groupAccess.requireMember(groupId, userId);
        if (me.getRole() != GroupRole.OWNER) {
            throw new ForbiddenException("방장만 할 수 있어요");
        }
        return me;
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
