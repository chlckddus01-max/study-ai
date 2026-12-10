package com.studyai.backend.common;

/** 로그인이 필요하거나 로그인 정보가 틀림 (→ 401) */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
