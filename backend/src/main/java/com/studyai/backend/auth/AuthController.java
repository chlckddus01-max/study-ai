package com.studyai.backend.auth;

import com.studyai.backend.user.UserResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** 가입. 성공하면 201 + 사용자 정보 (토큰은 로그인에서 받는다). 이미 있는 이메일이면 409 */
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse signup(@Valid @RequestBody SignupRequest request) {
        return authService.signup(request);
    }

    /** 로그인. 성공하면 accessToken(24시간)과 사용자 정보. 실패하면 401 */
    @PostMapping("/login")
    public AuthService.LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    public record SignupRequest(
            @NotBlank(message = "이메일을 입력해 주세요")
            @Email(message = "이메일 형식이 맞지 않아요")
            @Size(max = 255, message = "이메일이 너무 길어요")
            String email,

            // BCrypt는 72바이트까지만 쓰므로 그보다 긴 비밀번호는 받지 않는다
            @NotBlank(message = "비밀번호를 입력해 주세요")
            @Size(min = 8, max = 72, message = "비밀번호는 8자 이상 72자 이하로 입력해 주세요")
            String password,

            @NotBlank(message = "닉네임을 입력해 주세요")
            @Size(max = 30, message = "닉네임은 30자 이하로 입력해 주세요")
            String nickname) {
    }

    public record LoginRequest(
            @NotBlank(message = "이메일을 입력해 주세요") String email,
            @NotBlank(message = "비밀번호를 입력해 주세요") String password) {
    }
}
