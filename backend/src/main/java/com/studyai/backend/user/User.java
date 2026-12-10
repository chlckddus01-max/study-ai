package com.studyai.backend.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 회원 한 명. → users 테이블의 한 행. 비밀번호는 BCrypt 해시만 저장한다 (원문 저장 금지) */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;          // 소문자로 맞춰 저장 (로그인 때 대소문자 구분 안 함)

    @Column(nullable = false, length = 100)
    private String passwordHash;   // BCrypt 결과 ("$2a$10$..." 60자)

    @Column(nullable = false, length = 30)
    private String nickname;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public static User create(String email, String passwordHash, String nickname) {
        User user = new User();
        user.email = email;
        user.passwordHash = passwordHash;
        user.nickname = nickname;
        user.createdAt = LocalDateTime.now();
        return user;
    }

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }
}
