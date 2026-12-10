package com.studyai.backend.stats;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.group.GroupAccess;
import com.studyai.backend.stats.GroupStats.MemberStats;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/** 학습 현황 API. 집계만 하므로 쿼리 저장소를 바로 쓴다 */
@RestController
@RequiredArgsConstructor
public class StatsController {

    static final int RECENT_DAYS = 7;

    private final StatsQueryRepository queries;
    private final GroupAccess groupAccess;

    /** 그룹 멤버별 학습 현황 (전체 + 최근 7일). 그룹 멤버만 */
    @GetMapping("/api/groups/{groupId}/stats")
    public GroupStats groupStats(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId) {
        groupAccess.requireMember(groupId, user.id());
        LocalDateTime since = LocalDateTime.now().minusDays(RECENT_DAYS);
        return new GroupStats(groupId, since, queries.memberStats(groupId, since).stream()
                .map(r -> new MemberStats(r.userId(), r.nickname(), r.role(), r.userId().equals(user.id()),
                        r.total(), r.recent(), r.lastActivityAt()))
                .toList());
    }
}
