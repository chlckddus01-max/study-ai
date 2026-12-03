package com.studyai.backend.common;

/** 잘못된 요청 (→ 400). 메시지는 화면에 그대로 보여 줄 수 있는 문장으로 쓴다. */
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }
}
