package com.studyai.backend.stats;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 그룹 학습 현황: 멤버별 전체 값 + 최근 7일 값. 이 그룹 문서로 한 활동만 센다.
 * averageScore는 제출마다 (맞힌 수 / 문제 수 × 100)의 평균, 반올림한 정수 %. 푼 적이 없으면 null
 */
public record GroupStats(Long groupId, LocalDateTime recentSince, List<MemberStats> members) {

    public record MemberStats(
            Long userId,
            String nickname,
            String role,
            boolean me,
            Activity total,
            Activity recent,              // 최근 7일
            LocalDateTime lastActivityAt  // 마지막 퀴즈 제출 또는 질문. 활동이 없으면 null
    ) {
    }

    /**
     * quizCount: 푼 퀴즈 수(같은 퀴즈를 여러 번 풀어도 1), attemptCount: 제출 횟수, questionCount: AI에게 한 질문 수.
     * hintRate: 제출한 문제 중 글 힌트나 50:50을 쓴 문제의 비율(반올림한 정수 %). 푼 문제가 없으면 null
     */
    public record Activity(long quizCount, long attemptCount, Integer averageScore, long questionCount,
                           Integer hintRate) {
    }
}
