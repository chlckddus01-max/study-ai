package com.studyai.backend.home;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.chat.ChatRole;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 메인 화면(홈)용 "내" 데이터. 모두 로그인한 사용자 기준이라 경로에 사용자 id가 없다 (/api/me/...).
 * 조회만 하므로 서비스 계층 없이 쿼리 저장소를 바로 쓴다.
 */
@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class HomeController {

    static final int RECENT_LIMIT = 5;

    private final HomeQueryRepository queries;

    /** 내 모든 그룹의 최근 문서 5개 (그룹 이름 포함) */
    @GetMapping("/recent-documents")
    public List<RecentDocument> recentDocuments(@AuthenticationPrincipal AuthUser user) {
        return queries.findRecentDocuments(user.id(), PageRequest.of(0, RECENT_LIMIT));
    }

    /** 내가 최근에 한 질문 5개 (문서 이름 포함) */
    @GetMapping("/recent-questions")
    public List<RecentQuestion> recentQuestions(@AuthenticationPrincipal AuthUser user) {
        return queries.findRecentQuestions(user.id(), ChatRole.USER, PageRequest.of(0, RECENT_LIMIT));
    }

    /** 이어서 공부하기: 마지막으로 질문한 문서와 그 질문. 아직 질문한 적이 없으면 204 (본문 없음) */
    @GetMapping("/continue")
    public ResponseEntity<RecentQuestion> continueStudy(@AuthenticationPrincipal AuthUser user) {
        return queries.findRecentQuestions(user.id(), ChatRole.USER, PageRequest.of(0, 1)).stream()
                .findFirst()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
