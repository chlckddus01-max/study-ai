package com.studyai.backend.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * CORS: 브라우저는 다른 주소(origin)의 API 호출을 기본적으로 막는다.
 * 배포 후 프론트(https://xxx.vercel.app)와 백엔드(https://xxx.onrender.com)는 주소가 달라서,
 * 백엔드가 "이 주소에서 온 요청은 허락한다"고 응답 헤더로 알려 줘야 한다.
 * 허용 주소는 환경변수 CORS_ALLOWED_ORIGINS (쉼표로 여러 개)로 받는다.
 *
 * Spring Security가 인증 검사보다 먼저 CORS를 처리해야 해서(사전 요청 OPTIONS에는 토큰이 없다)
 * WebMvcConfigurer 대신 CorsConfigurationSource 빈으로 만들고, SecurityConfig의 cors()가 이 빈을 쓴다.
 */
@Configuration
public class CorsConfig {

    private final String[] allowedOrigins;

    public CorsConfig(@Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // allowedOriginPatterns: "https://study-ai-*.vercel.app" 같은 패턴도 쓸 수 있다 (Vercel 미리보기 배포용)
        config.setAllowedOriginPatterns(trimmed());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        // Authorization: 로그인 토큰을 담는 헤더. 허용하지 않으면 브라우저가 토큰을 붙인 요청을 막는다
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setExposedHeaders(List.of("Content-Disposition")); // PDF 파일명 헤더를 프론트에서 읽을 수 있게
        config.setMaxAge(3600L); // 사전 요청(OPTIONS) 결과를 브라우저가 1시간 기억

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    private List<String> trimmed() {
        return Arrays.stream(allowedOrigins)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
