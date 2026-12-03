package com.studyai.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 전체 컨텍스트 로딩 확인. 로컬 Docker의 PostgreSQL·Redis가 떠 있어야 한다.
 * LLM은 호출하지 않으므로 API 키는 더미 값으로 채운다.
 */
@SpringBootTest(properties = "GEMINI_API_KEY=test-dummy-key")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
