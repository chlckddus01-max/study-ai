package com.studyai.backend.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 관리자(/api/admin/**)를 쓸 수 있는 이메일: 데모 계정 + 환경변수 ADMIN_EMAILS(쉼표로 여러 개).
 * 관리자 표시를 DB에 따로 두지 않고 설정으로 정한다 (관리자가 1~2명뿐이라)
 */
@Component
public class AdminPolicy {

    private final Set<String> adminEmails;

    public AdminPolicy(@Value("${app.demo.email}") String demoEmail,
                       @Value("${app.admin-emails:}") String[] adminEmails) {
        this.adminEmails = Stream.concat(Stream.of(demoEmail), Arrays.stream(adminEmails))
                .map(e -> e.strip().toLowerCase(Locale.ROOT))
                .filter(e -> !e.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean isAdmin(String email) {
        return email != null && adminEmails.contains(email.toLowerCase(Locale.ROOT));
    }
}
