package com.studyai.backend.stats;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.group.GroupAccess;
import com.studyai.backend.stats.GroupStats.MemberStats;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/** 학습 현황 API. 집계만 하므로 쿼리 저장소를 바로 쓴다 */
@RestController
@RequiredArgsConstructor
public class StatsController {

    static final int RECENT_DAYS = 7;
    static final int WRONG_ANSWER_LIMIT = 50;
    // "이번 주"는 사용자 기준인 한국 시간으로 정한다 (Render 서버 시계는 UTC)
    static final ZoneId USER_ZONE = ZoneId.of("Asia/Seoul");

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

    /** 내 오답 노트 (최근에 틀린 순, 최대 50개). groupId를 주면 그 그룹만 (멤버가 아니면 403) */
    @GetMapping("/api/me/wrong-answers")
    public List<WrongAnswer> wrongAnswers(@AuthenticationPrincipal AuthUser user,
                                          @RequestParam(required = false) Long groupId) {
        if (groupId != null) {
            groupAccess.requireMember(groupId, user.id());
        }
        return queries.wrongAnswers(user.id(), groupId, WRONG_ANSWER_LIMIT);
    }

    /** 메인 화면 "이번 주" 요약: 한국 시간 이번 주 월요일 0시부터 */
    @GetMapping("/api/me/weekly")
    public WeeklySummary weekly(@AuthenticationPrincipal AuthUser user) {
        ZonedDateTime mondayKst = ZonedDateTime.now(USER_ZONE)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .toLocalDate().atStartOfDay(USER_ZONE);
        // DB에는 서버 시간대의 LocalDateTime(now())으로 저장돼 있으니, 월요일 0시(한국)를 서버 시간대로 바꿔 비교한다
        LocalDateTime since = mondayKst.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        LocalDate weekStart = mondayKst.toLocalDate();
        return queries.weekly(user.id(), since, weekStart);
    }
}
