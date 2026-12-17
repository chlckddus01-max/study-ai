package com.studyai.backend.quiz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface QuizHelpUsageRepository extends JpaRepository<QuizHelpUsage, Long> {

    /** 아직 제출에 묶이지 않은(이번 풀이 중인) 이 사람의 도움 기록 */
    List<QuizHelpUsage> findByUserIdAndQuestionIdInAndAttemptIdIsNull(Long userId, Collection<Long> questionIds);

    boolean existsByUserIdAndQuestionIdAndKindAndAttemptIdIsNull(Long userId, Long questionId, HelpKind kind);
}
