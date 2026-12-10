package com.studyai.backend.user;

/** 화면에 보여 줄 사용자 정보. 비밀번호 해시는 절대 내보내지 않는다 */
public record UserResponse(Long id, String email, String nickname) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname());
    }
}
