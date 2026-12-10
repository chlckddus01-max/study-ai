package com.studyai.backend.support;

import com.studyai.backend.auth.AdminPolicy;
import com.studyai.backend.auth.JwtTokenProvider;
import com.studyai.backend.auth.SecurityConfig;
import com.studyai.backend.common.CorsConfig;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

/**
 * @WebMvcTest(컨트롤러만 띄우는 테스트)는 우리 SecurityConfig를 읽지 않고 Spring 기본 보안을 쓴다.
 * 이 설정을 @Import하면 실제 서버와 같은 보안 규칙(공개 경로, 401/403 형식)으로 테스트한다.
 */
@TestConfiguration
@Import({SecurityConfig.class, JwtTokenProvider.class, AdminPolicy.class, CorsConfig.class})
public class WebMvcSecurityTestConfig {
}
