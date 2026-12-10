package com.studyai.backend.auth;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Spring Security 설정. 요청은 컨트롤러에 닿기 전에 "필터 체인"을 차례로 지난다:
 *   CorsFilter → JwtAuthenticationFilter(토큰 → 사용자) → AuthorizationFilter(이 주소에 들어올 수 있나?) → 컨트롤러
 *
 * - 세션을 만들지 않는다(STATELESS): 로그인 상태는 서버가 기억하지 않고, 요청마다 토큰으로 확인한다.
 * - CSRF 보호를 끈다: CSRF는 브라우저가 쿠키를 자동으로 보내는 점을 노린 공격이다.
 *   우리는 쿠키가 아니라 Authorization 헤더로 토큰을 보내므로 해당하지 않는다.
 * - 인증 실패는 401, 권한 없음은 403을 ApiExceptionHandler와 같은 {"message": ...} 형식으로 응답한다.
 */
@Configuration
public class SecurityConfig {

    static final String UNAUTHORIZED_MESSAGE = "로그인이 필요해요";
    static final String FORBIDDEN_MESSAGE = "접근 권한이 없어요";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtTokenProvider tokenProvider,
                                                   AdminPolicy adminPolicy) throws Exception {
        http
                .cors(Customizer.withDefaults()) // CorsConfig의 CorsConfigurationSource 빈을 쓴다
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // SSE(비동기 응답)가 이어서 보내는 단계와 에러 페이지는 처음 요청에서 이미 검사를 통과했다
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll() // CORS 사전 요청
                        .requestMatchers("/api/auth/**", "/api/hello", "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                writeError(res, HttpServletResponse.SC_UNAUTHORIZED, UNAUTHORIZED_MESSAGE))
                        .accessDeniedHandler((req, res, ex) ->
                                writeError(res, HttpServletResponse.SC_FORBIDDEN, FORBIDDEN_MESSAGE)))
                // 아이디·비밀번호 폼 로그인 필터 자리 앞에 JWT 필터를 끼워 넣는다
                .addFilterBefore(new JwtAuthenticationFilter(tokenProvider, adminPolicy),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // 고정 문구라 JSON 라이브러리 없이 직접 쓴다 (따옴표·역슬래시가 들어가지 않음)
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }
}
