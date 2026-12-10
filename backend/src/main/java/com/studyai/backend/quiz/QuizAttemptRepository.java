package com.studyai.backend.quiz;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    // 여러 퀴즈의 내 최고 점수를 GROUP BY 한 번으로 (퀴즈마다 MAX 쿼리를 부르지 않게)
    @Query("""
            SELECT new com.studyai.backend.quiz.BestScore(a.quiz.id, MAX(a.score), COUNT(a))
            FROM QuizAttempt a
            WHERE a.userId = :userId AND a.quiz.id IN :quizIds
            GROUP BY a.quiz.id
            """)
    List<BestScore> findBestScores(@Param("userId") Long userId, @Param("quizIds") Collection<Long> quizIds);
}
