package com.studyai.backend.user;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.common.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;

    /**
     * 내 정보. @AuthenticationPrincipal: JwtAuthenticationFilter가 토큰에서 꺼내 둔 사용자를 받는다.
     * 토큰은 유효하지만 그사이 계정이 없어진 경우는 401 → 프론트가 로그아웃 처리
     */
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthUser authUser) {
        return userRepository.findById(authUser.id())
                .map(UserResponse::from)
                .orElseThrow(() -> new UnauthorizedException("로그인 정보를 찾을 수 없어요. 다시 로그인해 주세요"));
    }
}
