package com.studyai.backend.group;

import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * 서버가 시작될 때 한 번 실행 (ApplicationRunner):
 * 1. 데모 계정이 없으면 만든다. 비밀번호는 환경변수 DEMO_PASSWORD. 없으면 아무도 모르는 무작위 비밀번호(로그인 불가)
 * 2. 데모 계정의 기본 그룹("데모 그룹")이 없으면 만든다
 * 3. 존재하지 않는 그룹을 가리키는 문서(로그인 기능 전에 groupId=1로 올린 문서)를 기본 그룹으로 옮긴다
 *
 * 몇 번을 다시 실행해도 결과가 같다(이미 있으면 건너뜀). 문서는 지우지 않고 user_id/group_id 값만 바꾼다.
 */
@Slf4j
@Component
public class DemoDataInitializer implements ApplicationRunner {

    static final String DEMO_NICKNAME = "데모";
    static final String DEMO_GROUP_NAME = "데모 그룹";
    static final String DEMO_GROUP_DESCRIPTION = "로그인 기능이 생기기 전에 올린 문서가 모여 있는 기본 그룹";

    private final UserRepository userRepository;
    private final StudyGroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final DocumentRepository documentRepository;
    private final GroupService groupService;
    private final PasswordEncoder passwordEncoder;
    private final String demoEmail;
    private final String demoPassword;
    private final boolean enabled;

    public DemoDataInitializer(UserRepository userRepository, StudyGroupRepository groupRepository,
                               GroupMemberRepository memberRepository, DocumentRepository documentRepository,
                               GroupService groupService, PasswordEncoder passwordEncoder,
                               @Value("${app.demo.email}") String demoEmail,
                               @Value("${app.demo.password:}") String demoPassword,
                               @Value("${app.demo.init-on-startup:true}") boolean enabled) {
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.memberRepository = memberRepository;
        this.documentRepository = documentRepository;
        this.groupService = groupService;
        this.passwordEncoder = passwordEncoder;
        this.demoEmail = demoEmail.strip().toLowerCase(Locale.ROOT);
        this.demoPassword = demoPassword;
        this.enabled = enabled;
    }

    // 같은 클래스 안에서 initialize()를 부르면 @Transactional 프록시를 거치지 않으므로, 여기에도 붙인다
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (enabled) {
            initialize();
        }
    }

    /** 하나라도 실패하면 전부 취소되도록 한 트랜잭션 */
    @Transactional
    public Result initialize() {
        User demo = ensureDemoUser();
        // 기본 그룹을 만들기 "전에" 고아 문서를 찾는다 (새 그룹 id가 예전 groupId와 우연히 같아질 수 있어서)
        List<Long> orphanDocumentIds = documentRepository.findIdsWithoutExistingGroup();
        StudyGroup group = ensureDemoGroup(demo);
        int moved = orphanDocumentIds.isEmpty() ? 0
                : documentRepository.moveToGroup(orphanDocumentIds, demo.getId(), group.getId());
        if (moved > 0) {
            log.info("기존 문서 {}개를 데모 그룹(id={})으로 옮김: {}", moved, group.getId(), orphanDocumentIds);
        }
        return new Result(demo.getId(), group.getId(), moved);
    }

    private User ensureDemoUser() {
        User demo = userRepository.findByEmail(demoEmail).orElse(null);
        boolean hasPassword = demoPassword != null && !demoPassword.isBlank();
        if (demo == null) {
            String password = hasPassword ? demoPassword : randomPassword();
            demo = userRepository.save(User.create(demoEmail, passwordEncoder.encode(password), DEMO_NICKNAME));
            log.info("데모 계정 생성: {}", demoEmail);
            if (!hasPassword) {
                log.warn("DEMO_PASSWORD가 없어 데모 계정에 무작위 비밀번호를 넣었어요. 데모 계정으로 로그인하려면 DEMO_PASSWORD를 설정하고 다시 시작하세요");
            }
        } else if (hasPassword && !passwordEncoder.matches(demoPassword, demo.getPasswordHash())) {
            // DEMO_PASSWORD를 나중에 설정하거나 바꾼 경우 반영 (변경 감지로 UPDATE)
            demo.changePasswordHash(passwordEncoder.encode(demoPassword));
            log.info("데모 계정 비밀번호를 DEMO_PASSWORD로 바꿈");
        }
        return demo;
    }

    private StudyGroup ensureDemoGroup(User demo) {
        List<StudyGroup> owned = groupRepository.findByOwnerIdOrderById(demo.getId());
        if (!owned.isEmpty()) {
            return owned.getFirst();
        }
        StudyGroup group = groupRepository.save(StudyGroup.create(DEMO_GROUP_NAME, DEMO_GROUP_DESCRIPTION,
                groupService.newInviteCode(), demo));
        memberRepository.save(GroupMember.of(group, demo, GroupRole.OWNER));
        log.info("데모 그룹 생성: id={}", group.getId());
        return group;
    }

    private static String randomPassword() {
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    public record Result(Long demoUserId, Long demoGroupId, int movedDocuments) {
    }
}
