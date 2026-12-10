package com.studyai.backend.auth;

/** 토큰에서 꺼낸 "지금 요청한 사람". 컨트롤러에서 @AuthenticationPrincipal AuthUser로 받는다 */
public record AuthUser(Long id, String email) {
}
