package com.studyai.backend.quiz;

import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.DocumentAccess;
import com.studyai.backend.quiz.QuizResponses.HintResponse;
import com.studyai.backend.quiz.QuizResponses.SourceHintResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 퀴즈 힌트 두 단계: 1단계 글 힌트, 2단계 근거 페이지. 정답은 알려 주지 않고 다시 생각하고 다시 읽게 돕는다.
 * AI를 새로 부르지 않는다: 글 힌트는 퀴즈를 만들 때 함께 받아 둔 것, 근거 페이지는 문제에 저장된 값.
 * 요청할 때마다 quiz_hint_requests에 기록해, 제출할 때 "이 문제는 힌트 몇 단계까지 보고 풀었다"를 서버가 직접 표시한다.
 */
@Service
@RequiredArgsConstructor
public class QuizHintService {

    private final QuizQuestionRepository questionRepository;
    private final QuizHintRequestRepository requestRepository;
    private final QuizRepository quizRepository;
    private final DocumentAccess documentAccess;

    /** 1단계: 글 힌트 */
    @Transactional
    public HintResponse hint(Long quizId, Long questionId, Long userId) {
        QuizQuestion q = requireQuestion(quizId, questionId, userId);
        if (q.getHint() == null) {
            // 힌트 기능 전에 만든 퀴즈. 화면은 1단계를 건너뛰지만, 직접 호출하면 404 (AI를 새로 부르지 않는다)
            throw new NotFoundException("이 문제에는 글 힌트가 없어요. 근거 페이지 힌트를 써 보세요");
        }
        record(userId, questionId, QuizHintRequest.TEXT);
        return new HintResponse(questionId, q.getHint());
    }

    /** 2단계: 근거 페이지. 모든 문제에 있으므로 힌트가 없는 예전 퀴즈도 이것은 쓸 수 있다 */
    @Transactional
    public SourceHintResponse sourceHint(Long quizId, Long questionId, Long userId) {
        QuizQuestion q = requireQuestion(quizId, questionId, userId);
        record(userId, questionId, QuizHintRequest.SOURCE);
        return new SourceHintResponse(questionId, q.getSourcePage());
    }

    /** 이번 풀이(아직 제출 전)에서 문제마다 받은 가장 높은 힌트 단계: {문제 id: 1 또는 2}. 안 받은 문제는 없음 */
    public Map<Long, Integer> pendingLevels(Long userId, Collection<Long> questionIds) {
        return maxLevels(requestRepository.findByUserIdAndQuestionIdInAndAttemptIdIsNull(userId, questionIds));
    }

    /**
     * 제출할 때: 이번 풀이에서 받은 힌트 기록을 이 제출에 묶고, 문제별 가장 높은 단계를 돌려준다.
     * 호출하는 쪽(QuizService.submit)의 트랜잭션 안에서 실행된다 → 엔티티 값만 바꾸면 커밋 때 UPDATE된다
     */
    Map<Long, Integer> attachPending(Long userId, Collection<Long> questionIds, Long attemptId) {
        List<QuizHintRequest> pending = requestRepository.findByUserIdAndQuestionIdInAndAttemptIdIsNull(userId, questionIds);
        pending.forEach(r -> r.attachTo(attemptId));
        return maxLevels(pending);
    }

    private void record(Long userId, Long questionId, int level) {
        // 이번 풀이에서 이미 받은 단계면 다시 기록하지 않는다 (새로고침 후 다시 눌러도 한 번으로 센다)
        if (!requestRepository.existsByUserIdAndQuestionIdAndLevelAndAttemptIdIsNull(userId, questionId, level)) {
            requestRepository.save(new QuizHintRequest(userId, questionId, level));
        }
    }

    private QuizQuestion requireQuestion(Long quizId, Long questionId, Long userId) {
        Quiz quiz = quizRepository.findById(quizId).orElseThrow(() -> new NotFoundException("퀴즈를 찾을 수 없어요"));
        documentAccess.requireMember(quiz.getDocumentId(), userId);
        return questionRepository.findById(questionId)
                .filter(found -> found.getQuiz().getId().equals(quizId))
                .orElseThrow(() -> new NotFoundException("이 퀴즈에 없는 문제예요"));
    }

    private static Map<Long, Integer> maxLevels(List<QuizHintRequest> requests) {
        Map<Long, Integer> map = new HashMap<>();
        for (QuizHintRequest r : requests) {
            map.merge(r.getQuestionId(), r.getLevel(), Math::max); // 같은 문제면 큰 단계를 남긴다
        }
        return map;
    }
}
