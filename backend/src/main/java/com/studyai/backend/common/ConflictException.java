package com.studyai.backend.common;

/** 이미 있는 값과 충돌 (→ 409). 예: 이미 가입된 이메일 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
