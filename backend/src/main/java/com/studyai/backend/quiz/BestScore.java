package com.studyai.backend.quiz;

/** 퀴즈별 내 최고 점수와 푼 횟수 */
public record BestScore(Long quizId, Integer bestScore, Long attemptCount) {
}
