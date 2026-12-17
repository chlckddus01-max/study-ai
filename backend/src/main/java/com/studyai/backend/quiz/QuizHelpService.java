package com.studyai.backend.quiz;

import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.DocumentAccess;
import com.studyai.backend.quiz.QuizResponses.FiftyFiftyResponse;
import com.studyai.backend.quiz.QuizResponses.HintResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 퀴즈 도움(글 힌트, 50:50). AI를 새로 부르지 않는다: 글 힌트는 퀴즈를 만들 때 함께 받아 둔 것, 50:50은 저장된 정답으로 계산.
 * 요청할 때마다 quiz_help_usages에 기록해, 제출할 때 "이 문제는 힌트를 보고 풀었다"를 서버가 직접 표시한다.
 */
@Service
@RequiredArgsConstructor
public class QuizHelpService {

    private final QuizQuestionRepository questionRepository;
    private final QuizHelpUsageRepository usageRepository;
    private final QuizRepository quizRepository;
    private final DocumentAccess documentAccess;

    @Transactional
    public HintResponse hint(Long quizId, Long questionId, Long userId) {
        QuizQuestion q = requireQuestion(quizId, questionId, userId);
        if (q.getHint() == null) {
            // 힌트 기능 전에 만든 퀴즈. 화면은 버튼을 숨기지만, 직접 호출하면 404 (AI를 새로 부르지 않는다)
            throw new NotFoundException("이 문제에는 글 힌트가 없어요. 50:50을 써 보세요");
        }
        record(userId, questionId, HelpKind.HINT);
        return new HintResponse(questionId, q.getHint());
    }

    @Transactional
    public FiftyFiftyResponse fiftyFifty(Long quizId, Long questionId, Long userId) {
        QuizQuestion q = requireQuestion(quizId, questionId, userId);
        record(userId, questionId, HelpKind.FIFTY_FIFTY);
        return new FiftyFiftyResponse(questionId, removedOptions(q, userId));
    }

    /**
     * 지울 오답 2개. 같은 사람·같은 문제면 몇 번을 요청해도 늘 같은 2개다.
     * 요청마다 무작위로 고르면, 두 번 요청해 지워진 보기를 합쳐 정답을 알아낼 수 있기 때문 (오답 3개 중 2개씩 두 번 → 3개 전부).
     * Random에 같은 씨앗(seed)을 주면 늘 같은 순서의 "무작위" 수가 나온다.
     */
    static List<Integer> removedOptions(QuizQuestion q, Long userId) {
        List<Integer> wrong = new ArrayList<>();
        for (int i = 0; i < q.getOptions().size(); i++) {
            if (i != q.getAnswerIndex()) wrong.add(i);
        }
        Collections.shuffle(wrong, new Random(q.getId() * 1_000_003L + userId));
        List<Integer> removed = new ArrayList<>(wrong.subList(0, 2));
        Collections.sort(removed);
        return removed;
    }

    /** 이번 풀이(아직 제출 전)에서 이미 받은 도움: {문제 id: 종류들} */
    public Map<Long, Set<HelpKind>> pendingHelp(Long userId, Collection<Long> questionIds) {
        return toMap(usageRepository.findByUserIdAndQuestionIdInAndAttemptIdIsNull(userId, questionIds));
    }

    /**
     * 제출할 때: 이번 풀이에서 받은 도움 기록을 이 제출에 묶고, 문제별 사용 여부를 돌려준다.
     * 호출하는 쪽(QuizService.submit)의 트랜잭션 안에서 실행된다 → 엔티티 값만 바꾸면 커밋 때 UPDATE된다
     */
    Map<Long, Set<HelpKind>> attachPending(Long userId, Collection<Long> questionIds, Long attemptId) {
        List<QuizHelpUsage> pending = usageRepository.findByUserIdAndQuestionIdInAndAttemptIdIsNull(userId, questionIds);
        pending.forEach(u -> u.attachTo(attemptId));
        return toMap(pending);
    }

    private void record(Long userId, Long questionId, HelpKind kind) {
        // 이번 풀이에서 이미 받은 도움이면 다시 기록하지 않는다 (새로고침 후 다시 눌러도 한 번으로 센다)
        if (!usageRepository.existsByUserIdAndQuestionIdAndKindAndAttemptIdIsNull(userId, questionId, kind)) {
            usageRepository.save(new QuizHelpUsage(userId, questionId, kind));
        }
    }

    private QuizQuestion requireQuestion(Long quizId, Long questionId, Long userId) {
        Quiz quiz = quizRepository.findById(quizId).orElseThrow(() -> new NotFoundException("퀴즈를 찾을 수 없어요"));
        documentAccess.requireMember(quiz.getDocumentId(), userId);
        QuizQuestion q = questionRepository.findById(questionId)
                .filter(found -> found.getQuiz().getId().equals(quizId))
                .orElseThrow(() -> new NotFoundException("이 퀴즈에 없는 문제예요"));
        return q;
    }

    private static Map<Long, Set<HelpKind>> toMap(List<QuizHelpUsage> usages) {
        Map<Long, Set<HelpKind>> map = new HashMap<>();
        for (QuizHelpUsage u : usages) {
            map.computeIfAbsent(u.getQuestionId(), k -> EnumSet.noneOf(HelpKind.class)).add(u.getKind());
        }
        return map;
    }
}
