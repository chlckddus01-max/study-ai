package com.studyai.backend.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 요청마다 한 번 실행되는 필터: "Authorization: Bearer <토큰>" 헤더를 읽어 토큰이 유효하면
 * SecurityContext에 "이 요청은 누구의 것"이라고 기록한다. 컨트롤러는 @AuthenticationPrincipal AuthUser로 꺼내 쓴다.
 *
 * 토큰이 없거나 틀려도 여기서 막지 않는다. 그냥 "로그인 안 한 요청"으로 다음 단계로 넘기고,
 * 주소별 허용 여부는 SecurityConfig의 authorizeHttpRequests가 판단한다 (막히면 401).
 *
 * @Component를 붙이지 않는 이유: 붙이면 Spring Boot가 일반 서블릿 필터로도 등록해서 두 번 실행된다.
 * SecurityConfig에서 직접 만들어 Security 필터 체인에만 넣는다.
 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider tokenProvider;
    private final AdminPolicy adminPolicy;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            tokenProvider.parse(header.substring(BEARER_PREFIX.length()).trim()).ifPresent(user -> {
                List<SimpleGrantedAuthority> roles = new ArrayList<>();
                roles.add(new SimpleGrantedAuthority("ROLE_USER"));
                if (adminPolicy.isAdmin(user.email())) {
                    roles.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                }
                var authentication = new UsernamePasswordAuthenticationToken(user, null, roles);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }
        chain.doFilter(request, response);
    }
}
