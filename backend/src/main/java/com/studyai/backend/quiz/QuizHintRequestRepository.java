package com.studyai.backend.quiz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface QuizHintRequestRepository extends JpaRepository<QuizHintRequest, Long> {

    /** 아직 제출에 묶이지 않은(이번 풀이 중인) 이 사람의 힌트 기록 */
    List<QuizHintRequest> findByUserIdAndQuestionIdInAndAttemptIdIsNull(Long userId, Collection<Long> questionIds);

    boolean existsByUserIdAndQuestionIdAndLevelAndAttemptIdIsNull(Long userId, Long questionId, int level);
}
