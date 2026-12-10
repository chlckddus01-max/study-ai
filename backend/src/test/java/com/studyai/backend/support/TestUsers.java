package com.studyai.backend.support;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.auth.JwtTokenProvider;
import com.studyai.backend.group.GroupService;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * 테스트용 사용자 만들기 + "Bearer <토큰>" 헤더 값.
 * (@SpringBootTest는 테스트 폴더의 @Component도 읽는다. 테스트가 @Transactional이면 만든 사용자도 롤백된다)
 */
@Component
@RequiredArgsConstructor
public class TestUsers {

    private final UserRepository userRepository;
    private final JwtTokenProvider tokenProvider;
    private final GroupService groupService;

    public User create(String nickname) {
        String email = nickname.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.local";
        // 테스트에서는 로그인 API를 거치지 않으므로 해시 대신 아무 값이나 넣는다
        return userRepository.save(User.create(email, "{test}not-a-real-hash", nickname));
    }

    /** 이 사용자가 OWNER인 새 그룹을 만들고 그룹 id를 돌려준다 */
    public Long groupOwnedBy(User owner) {
        return groupService.create(owner.getId(), owner.getNickname() + "의 그룹", null).id();
    }

    public User save(User user) {
        return userRepository.save(user);
    }

    public String bearer(User user) {
        return "Bearer " + tokenProvider.createToken(user);
    }

    /** 새 사용자를 만들고 그 사용자의 헤더 값을 돌려준다 */
    public String newBearer() {
        return bearer(create("tester"));
    }

    /** 모든 요청에 기본으로 이 토큰을 붙이는 MockMvc. 요청에서 Authorization을 직접 주면 그 값이 우선한다 */
    public static MockMvc mockMvcWithToken(WebApplicationContext context, String bearer) {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(MockMvcRequestBuilders.get("/").header(HttpHeaders.AUTHORIZATION, bearer))
                .build();
    }

    /** @WebMvcTest용: 토큰 없이 "이 사용자로 로그인한 상태"를 만든다 */
    public static RequestPostProcessor loggedIn(long userId) {
        AuthUser user = new AuthUser(userId, "user" + userId + "@test.local");
        return authentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }
}
