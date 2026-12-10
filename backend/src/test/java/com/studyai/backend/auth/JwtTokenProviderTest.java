package com.studyai.backend.auth;

import com.studyai.backend.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 토큰 만들기·검증 단위 테스트 (Spring 없이) */
class JwtTokenProviderTest {

    static final String SECRET = "unit-test-secret-0123456789-abcdefghij";

    static User user(long id) {
        User user = User.create("u" + id + "@test.local", "{test}x", "유저");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void tokenRoundTripsUserIdAndEmail() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, Duration.ofHours(24));
        AuthUser parsed = provider.parse(provider.createToken(user(7))).orElseThrow();
        assertThat(parsed.id()).isEqualTo(7L);
        assertThat(parsed.email()).isEqualTo("u7@test.local");
    }

    @Test
    void expiredTokenIsRejected() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, Duration.ofSeconds(-1));
        assertThat(provider.parse(provider.createToken(user(1)))).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String token = new JwtTokenProvider("another-secret-0123456789-abcdefghijkl", Duration.ofHours(1)).createToken(user(1));
        assertThat(new JwtTokenProvider(SECRET, Duration.ofHours(1)).parse(token)).isEmpty();
    }

    @Test
    void garbageIsRejected() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, Duration.ofHours(1));
        assertThat(provider.parse("abc")).isEmpty();
        assertThat(provider.parse("")).isEmpty();
    }

    @Test
    void shortSecretFailsAtStartup() {
        assertThatThrownBy(() -> new JwtTokenProvider("too-short", Duration.ofHours(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32자");
    }
}
