package com.studyai.backend.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS: 브라우저는 다른 주소(origin)의 API 호출을 기본적으로 막는다.
 * 배포 후 프론트(https://xxx.vercel.app)와 백엔드(https://xxx.onrender.com)는 주소가 달라서,
 * 백엔드가 "이 주소에서 온 요청은 허락한다"고 응답 헤더로 알려 줘야 한다.
 * 허용 주소는 환경변수 CORS_ALLOWED_ORIGINS (쉼표로 여러 개)로 받는다.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;

    public CorsConfig(@Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                // allowedOriginPatterns: "https://study-ai-*.vercel.app" 같은 패턴도 쓸 수 있다 (Vercel 미리보기 배포용)
                .allowedOriginPatterns(trimmed())
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("Content-Disposition") // PDF 파일명 헤더를 프론트에서 읽을 수 있게
                .maxAge(3600); // 사전 요청(OPTIONS) 결과를 브라우저가 1시간 기억
    }

    private String[] trimmed() {
        return java.util.Arrays.stream(allowedOrigins)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }
}
