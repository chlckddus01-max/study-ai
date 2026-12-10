package com.studyai.backend.common;

/** 로그인은 했지만 권한이 없음 (→ 403). 예: 내가 속하지 않은 그룹의 문서 */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
