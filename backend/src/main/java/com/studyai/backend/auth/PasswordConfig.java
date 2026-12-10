package com.studyai.backend.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class PasswordConfig {

    /**
     * BCrypt: 같은 비밀번호라도 매번 다른 해시가 나오고(salt), 일부러 느리게 계산해서 무작위 대입을 어렵게 만든다.
     * 저장: encode(원문) → "$2a$10$...". 확인: matches(입력값, 저장된 해시)
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
