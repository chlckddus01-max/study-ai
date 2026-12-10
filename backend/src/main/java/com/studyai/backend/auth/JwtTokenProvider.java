package com.studyai.backend.auth;

import com.studyai.backend.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * JWT(Access Token) 만들기와 검증.
 *
 * JWT = "header.payload.signature" 세 부분을 점으로 이은 문자열.
 * payload에 사용자 id·이메일·만료 시각을 담고, 서버만 아는 비밀키(JWT_SECRET)로 서명한다.
 * 누가 payload를 고치면 서명이 맞지 않아 검증에서 걸린다. → 서버는 DB 조회 없이 토큰만 보고 "누구인지" 안다.
 * (payload는 암호화가 아니라 인코딩이라 누구나 읽을 수 있다. 비밀번호 같은 값은 넣지 않는다)
 */
@Component
public class JwtTokenProvider {

    private static final String EMAIL_CLAIM = "email";

    private final SecretKey key;
    private final Duration expiration;

    public JwtTokenProvider(@Value("${app.jwt.secret}") String secret,
                            @Value("${app.jwt.expiration}") Duration expiration) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        // HS256은 32바이트(256비트) 이상의 키가 필요하다. 짧으면 시작할 때 바로 알려 준다
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET은 32자 이상이어야 해요 (지금 " + bytes.length + "바이트)");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.expiration = expiration;
    }

    public String createToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))   // sub: 사용자 id
                .claim(EMAIL_CLAIM, user.getEmail())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .signWith(key)                           // 키 길이에 맞는 HMAC-SHA 알고리즘으로 서명
                .compact();
    }

    /** 서명·만료를 검사하고 사용자 정보를 꺼낸다. 위조·만료·형식 오류면 빈 값 */
    public Optional<AuthUser> parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.of(new AuthUser(Long.valueOf(claims.getSubject()), claims.get(EMAIL_CLAIM, String.class)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
