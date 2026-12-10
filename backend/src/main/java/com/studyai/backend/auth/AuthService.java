package com.studyai.backend.auth;

import com.studyai.backend.common.ConflictException;
import com.studyai.backend.common.UnauthorizedException;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import com.studyai.backend.user.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    static final String LOGIN_FAILED_MESSAGE = "이메일 또는 비밀번호가 맞지 않아요";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;

    // 트랜잭션으로 묶지 않는다: unique 위반 예외를 잡아 409로 바꾸려면, 그 예외가 바깥 트랜잭션을 실패로 만들면 안 된다
    public UserResponse signup(AuthController.SignupRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("이미 가입된 이메일이에요");
        }
        User user = User.create(email, passwordEncoder.encode(request.password()), request.nickname().strip());
        try {
            return UserResponse.from(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            // 같은 이메일로 거의 동시에 가입한 경우: 위의 existsByEmail을 둘 다 통과해도 unique 제약에서 걸린다
            throw new ConflictException("이미 가입된 이메일이에요");
        }
    }

    @Transactional(readOnly = true)
    public LoginResponse login(AuthController.LoginRequest request) {
        User user = userRepository.findByEmail(normalizeEmail(request.email()))
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                // 이메일이 없는지, 비밀번호가 틀렸는지 구분하지 않는다 (가입된 이메일을 알아내지 못하게)
                .orElseThrow(() -> new UnauthorizedException(LOGIN_FAILED_MESSAGE));
        return new LoginResponse(tokenProvider.createToken(user), UserResponse.from(user));
    }

    static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public record LoginResponse(String accessToken, UserResponse user) {
    }
}
