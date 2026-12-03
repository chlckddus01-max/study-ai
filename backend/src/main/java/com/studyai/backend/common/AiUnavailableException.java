package com.studyai.backend.common;

/** AI 호출 실패 (공급자 장애, 요청 제한, 이상한 응답 등) → 503. 잠시 후 다시 시도하면 될 수 있는 오류 */
public class AiUnavailableException extends RuntimeException {
    public AiUnavailableException(String message) {
        super(message);
    }
}
