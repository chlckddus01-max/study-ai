package com.studyai.backend.stats;

import java.time.LocalDate;

/**
 * 메인 화면 "이번 주" 요약 (한국 시간 월요일 0시부터). 내 모든 그룹 기준.
 * wrongCount: 이번 주 제출에서 틀린(답하지 않은 것 포함) 문제 수의 합
 */
public record WeeklySummary(LocalDate weekStart, long quizCount, long attemptCount, Integer averageScore,
                            long wrongCount, long questionCount) {
}
