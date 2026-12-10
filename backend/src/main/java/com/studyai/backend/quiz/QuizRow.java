package com.studyai.backend.quiz;

import java.time.LocalDateTime;

/** 퀴즈 목록 조회 결과 한 줄 (내 점수를 붙이기 전) */
public record QuizRow(Long id, Long documentId, String documentName, int questionCount,
                      LocalDateTime createdAt, String createdByNickname) {
}
