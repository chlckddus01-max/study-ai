package com.studyai.backend.auth;

import com.studyai.backend.support.TestUsers;
import com.studyai.backend.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 공개 경로 / 401 / 403 규칙 확인 */
@SpringBootTest(properties = {"GEMINI_API_KEY=test-dummy-key", "app.admin-emails=boss@test.local"})
@AutoConfigureMockMvc
@Transactional
class SecurityApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TestUsers testUsers;

    @Autowired
    JwtTokenProvider tokenProvider;

    @Autowired
    com.studyai.backend.user.UserRepository userRepository;

    @org.springframework.beans.factory.annotation.Value("${app.demo.email}")
    String demoEmail;

    @Test
    void publicPathsNeedNoToken() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        // 인증 경로는 열려 있다 (본문이 비어서 400이지 401이 아님)
        mockMvc.perform(post("/api/auth/login")).andExpect(status().isBadRequest());
    }

    @Test
    void protectedPathWithoutTokenIs401Json() throws Exception {
        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(SecurityConfig.UNAUTHORIZED_MESSAGE));
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidTokenIs401() throws Exception {
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsLoggedInUser() throws Exception {
        User user = testUsers.create("민지");
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, testUsers.bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId()))
                .andExpect(jsonPath("$.nickname").value("민지"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void adminPathIs403ForNormalUserAndOpenForAdminEmail() throws Exception {
        mockMvc.perform(post("/api/admin/embeddings/backfill").header(HttpHeaders.AUTHORIZATION, testUsers.newBearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(SecurityConfig.FORBIDDEN_MESSAGE));

        User boss = User.create("boss@test.local", "{test}x", "관리자");
        String bossToken = "Bearer " + tokenProvider.createToken(testUsers.save(boss));
        mockMvc.perform(post("/api/admin/embeddings/backfill").header(HttpHeaders.AUTHORIZATION, bossToken))
                .andExpect(status().isOk());
    }

    @Test
    void demoAccountIsNotAdmin() throws Exception {
        // 데모 계정은 README에 비밀번호를 공개하므로 관리자가 아니다
        User demo = userRepository.findByEmail(demoEmail)
                .orElseGet(() -> testUsers.save(User.create(demoEmail, "{test}x", "데모")));
        mockMvc.perform(post("/api/admin/embeddings/backfill").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.createToken(demo)))
                .andExpect(status().isForbidden());
    }
}
