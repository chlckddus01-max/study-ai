package com.studyai.backend.group;

import com.studyai.backend.common.ForbiddenException;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * 데모 계정이 데모 그룹을 망가뜨리지 않게 막는다.
 * 데모 비밀번호는 README에 공개돼 있어 누구나 데모 계정으로 로그인할 수 있으므로,
 * 데모 계정으로는 데모 그룹에서 나가기·그룹 삭제·방장 넘기기를 할 수 없다 (403).
 *
 * 데모 그룹 = 데모 계정이 방장(owner_id)인 그룹 중 id가 가장 작은 것.
 * DemoDataInitializer와 scripts/seed-demo.sh가 같은 기준으로 데모 그룹을 찾는다.
 * 그래서 방장 넘기기도 막는다: 넘기면 다음 서버 시작 때 데모 그룹이 새로 하나 생긴다.
 */
@Component
public class DemoGroupPolicy {

    static final String MESSAGE = "데모 계정은 데모 그룹에서 나가거나 그룹을 삭제·양도할 수 없어요";

    private final UserRepository userRepository;
    private final StudyGroupRepository groupRepository;
    private final String demoEmail;

    public DemoGroupPolicy(UserRepository userRepository, StudyGroupRepository groupRepository,
                           @Value("${app.demo.email}") String demoEmail) {
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.demoEmail = demoEmail.strip().toLowerCase(Locale.ROOT);
    }

    /** 데모 계정이 데모 그룹에 대해 요청했으면 403 */
    public void requireNotDemoGroup(Long groupId, Long userId) {
        if (isDemoAccountInDemoGroup(groupId, userId)) {
            throw new ForbiddenException(MESSAGE);
        }
    }

    boolean isDemoAccountInDemoGroup(Long groupId, Long userId) {
        User demo = userRepository.findByEmail(demoEmail).orElse(null);
        if (demo == null || !demo.getId().equals(userId)) {
            return false;
        }
        List<StudyGroup> owned = groupRepository.findByOwnerIdOrderById(demo.getId());
        return !owned.isEmpty() && owned.getFirst().getId().equals(groupId);
    }
}
