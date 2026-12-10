package com.studyai.backend.auth;

import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 가입·로그인을 실제 PostgreSQL(Docker)로 검증. 테스트가 끝나면 롤백된다 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
@AutoConfigureMockMvc
@Transactional
class AuthApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JwtTokenProvider tokenProvider;

    @Test
    void signupStoresBcryptHashNotPlainPassword() throws Exception {
        signup("Alice@Example.com", "password123", "앨리스")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("alice@example.com")) // 소문자로 저장
                .andExpect(jsonPath("$.nickname").value("앨리스"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        User saved = userRepository.findByEmail("alice@example.com").orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2").isNotEqualTo("password123");
    }

    @Test
    void duplicateEmailIs409() throws Exception {
        signup("bob@example.com", "password123", "밥").andExpect(status().isCreated());
        signup("BOB@example.com", "password456", "밥2")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 가입된 이메일이에요"));
    }

    @Test
    void signupValidatesEmailAndPasswordLength() throws Exception {
        signup("not-an-email", "password123", "닉")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("email"))
                .andExpect(jsonPath("$.message").value("이메일 형식이 맞지 않아요"));
        signup("carol@example.com", "short", "닉")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("password"));
    }

    @Test
    void loginReturnsTokenThatIdentifiesUser() throws Exception {
        signup("dave@example.com", "password123", "데이브").andExpect(status().isCreated());

        String body = login("DAVE@example.com", "password123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("dave@example.com"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        String token = body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
        Long userId = userRepository.findByEmail("dave@example.com").orElseThrow().getId();
        assertThat(tokenProvider.parse(token)).contains(new AuthUser(userId, "dave@example.com"));
    }

    @Test
    void wrongPasswordOrUnknownEmailIs401WithSameMessage() throws Exception {
        signup("erin@example.com", "password123", "에린").andExpect(status().isCreated());

        login("erin@example.com", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(AuthService.LOGIN_FAILED_MESSAGE));
        login("nobody@example.com", "password123")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(AuthService.LOGIN_FAILED_MESSAGE));
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        signup("frank@example.com", "password123", "프랭크").andExpect(status().isCreated());
        String body = login("frank@example.com", "password123").andReturn().getResponse().getContentAsString();
        String token = body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");

        // 서명 부분의 한 글자를 바꾸면 검증 실패
        char last = token.charAt(token.length() - 2);
        String tampered = token.substring(0, token.length() - 2) + (last == 'A' ? 'B' : 'A') + token.charAt(token.length() - 1);
        assertThat(tokenProvider.parse(tampered)).isEmpty();
        assertThat(tokenProvider.parse("not.a.jwt")).isEmpty();
    }

    private org.springframework.test.web.servlet.ResultActions signup(String email, String password, String nickname)
            throws Exception {
        return mockMvc.perform(post("/api/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s","nickname":"%s"}""".formatted(email, password, nickname)));
    }

    private org.springframework.test.web.servlet.ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}""".formatted(email, password)));
    }
}
