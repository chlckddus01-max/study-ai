package com.studyai.backend.group;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * 초대 코드: 영문 대문자 + 숫자 8자리. 헷갈리는 글자(0/O, 1/I/L)는 뺐다.
 * 31^8 ≈ 8,500억 가지라 맞혀서 들어오기는 어렵다. SecureRandom: 예측하기 어려운 난수
 */
@Component
public class InviteCodeGenerator {

    static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final int LENGTH = 8;

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
