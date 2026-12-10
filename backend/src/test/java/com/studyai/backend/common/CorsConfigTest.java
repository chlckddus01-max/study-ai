package com.studyai.backend.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** CORS_ALLOWED_ORIGINS에 등록한 주소(패턴 포함)만 허용되는지 확인 */
@SpringBootTest(properties = {
        "GEMINI_API_KEY=test-dummy-key",
        "app.cors.allowed-origins=https://study-ai.vercel.app, https://study-ai-*.vercel.app"})
@AutoConfigureMockMvc
class CorsConfigTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void allowedOriginGetsCorsHeaders() throws Exception {
        // 토큰이 없어 401이지만, 허용한 주소라 CORS 헤더는 붙는다 (브라우저가 401 응답을 읽을 수 있게)
        mockMvc.perform(get("/api/users/me").header("Origin", "https://study-ai.vercel.app"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://study-ai.vercel.app"));
    }

    @Test
    void preflightForPreviewDeploymentPattern() throws Exception {
        // 브라우저가 POST 전에 보내는 사전 요청(OPTIONS)
        mockMvc.perform(options("/api/documents")
                        .header("Origin", "https://study-ai-git-feature-abc.vercel.app")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://study-ai-git-feature-abc.vercel.app"));
    }

    @Test
    void otherOriginIsRejected() throws Exception {
        mockMvc.perform(get("/api/users/me").header("Origin", "https://evil.example.com"))
                .andExpect(status().isForbidden());
    }
}
