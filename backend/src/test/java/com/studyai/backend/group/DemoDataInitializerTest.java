package com.studyai.backend.group;

import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 기존 문서 이전: 데모 계정·기본 그룹 생성 + 고아 문서 이동. 두 번 실행해도 같은 결과 (롤백) */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key",
        "app.demo.email=demo-init@test.local", "app.demo.password=demo-pass-123"})
@Transactional
class DemoDataInitializerTest {

    @Autowired
    DemoDataInitializer initializer;

    @Autowired
    UserRepository userRepository;

    @Autowired
    GroupMemberRepository memberRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void movesLegacyDocumentsIntoDemoGroupOnceAndKeepsThem() {
        long legacyDoc = insertDocument(1L, 987_654_321L); // 없는 그룹을 가리키는 문서

        DemoDataInitializer.Result first = initializer.initialize();

        User demo = userRepository.findByEmail("demo-init@test.local").orElseThrow();
        assertThat(passwordEncoder.matches("demo-pass-123", demo.getPasswordHash())).isTrue();
        assertThat(memberRepository.findWithGroup(first.demoGroupId(), demo.getId()))
                .get()
                .satisfies(m -> {
                    assertThat(m.getRole()).isEqualTo(GroupRole.OWNER);
                    assertThat(m.getGroup().getName()).isEqualTo(DemoDataInitializer.DEMO_GROUP_NAME);
                });

        // 문서는 지워지지 않고 데모 계정·데모 그룹으로 옮겨진다
        Map<String, Object> row = jdbc.queryForMap("SELECT user_id, group_id FROM documents WHERE id = ?", legacyDoc);
        assertThat(row).containsEntry("user_id", demo.getId()).containsEntry("group_id", first.demoGroupId());

        // 다시 실행해도 새로 만들거나 옮기는 것이 없다
        DemoDataInitializer.Result second = initializer.initialize();
        assertThat(second.demoUserId()).isEqualTo(first.demoUserId());
        assertThat(second.demoGroupId()).isEqualTo(first.demoGroupId());
        assertThat(second.movedDocuments()).isZero();
    }

    private long insertDocument(Long userId, Long groupId) {
        return jdbc.queryForObject("""
                INSERT INTO documents (file_name, status, progress, uploaded_at, user_id, group_id)
                VALUES ('legacy.pdf', 'DONE', 100, now(), ?, ?) RETURNING id""", Long.class, userId, groupId);
    }
}
