package com.studyai.backend.quiz;

import com.studyai.backend.ai.AiCost;
import com.studyai.backend.ai.AiUsage;
import com.studyai.backend.common.AiUnavailableException;
import com.studyai.backend.common.InvalidRequestException;
import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentAccess;
import com.studyai.backend.document.DocumentStatus;
import com.studyai.backend.group.GroupAccess;
import com.studyai.backend.quiz.QuizAi.DraftQuestion;
import com.studyai.backend.quiz.QuizAi.QuizDraft;
import com.studyai.backend.quiz.QuizResponses.AttemptResult;
import com.studyai.backend.quiz.QuizResponses.QuestionResult;
import com.studyai.backend.quiz.QuizResponses.QuestionView;
import com.studyai.backend.quiz.QuizResponses.QuizSummary;
import com.studyai.backend.quiz.QuizResponses.QuizView;
import com.studyai.backend.rag.DocumentChunkRepository;
import com.studyai.backend.rag.DocumentChunkRepository.PageText;
import com.studyai.backend.user.User;
import com.studyai.backend.user.UserRepository;
import com.studyai.backend.notification.NotificationEvents.QuizCreated;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 퀴즈 생성: 문서 조각을 고르게 골라 AI에게 보내고, 응답을 검사한 뒤 저장한다.
 * 권한 확인(문서 그룹의 멤버인지)은 컨트롤러가 먼저 한다.
 */
@Slf4j
@Service
public class QuizService {

    static final int MAX_ATTEMPTS = 2;           // AI 호출: 처음 1번 + 형식이 틀리면 다시 1번
    static final int MAX_MATERIAL_CHUNKS = 22;   // 조각 약 800자 × 22 ≈ 17,600자. 요약 한 묶음(15,000자)과 비슷한 크기

    private final DocumentChunkRepository chunkRepository;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository questionRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAnswerRepository answerRepository;
    private final DocumentAccess documentAccess;
    private final GroupAccess groupAccess;
    private final UserRepository userRepository;
    private final QuizAi ai;
    private final QuizHintService hintService;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final int minChunkChars;

    public QuizService(DocumentChunkRepository chunkRepository, QuizRepository quizRepository,
                       QuizQuestionRepository questionRepository, QuizAttemptRepository attemptRepository,
                       QuizAnswerRepository answerRepository, DocumentAccess documentAccess, GroupAccess groupAccess,
                       UserRepository userRepository, QuizAi ai, QuizHintService hintService,
                       TransactionTemplate tx, ApplicationEventPublisher events, @Value("${app.rag.min-chunk-chars}") int minChunkChars) {
        this.chunkRepository = chunkRepository;
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.attemptRepository = attemptRepository;
        this.answerRepository = answerRepository;
        this.documentAccess = documentAccess;
        this.groupAccess = groupAccess;
        this.userRepository = userRepository;
        this.ai = ai;
        this.hintService = hintService;
        this.tx = tx;
        this.events = events;
        this.minChunkChars = minChunkChars;
    }

    public QuizSummary create(Document doc, Long userId, int count) {
        if (doc.getStatus() != DocumentStatus.DONE) {
            throw new InvalidRequestException("아직 처리 중이거나 처리에 실패한 문서예요");
        }
        List<PageText> material = pickMaterial(doc.getId(), count);
        if (material.isEmpty()) {
            throw new InvalidRequestException("이 문서는 아직 질문 준비(임베딩)가 안 됐어요");
        }
        int pageCount = doc.getPageCount() == null ? 0 : doc.getPageCount();
        List<DraftQuestion> questions;
        AiCost cost;
        try (AiUsage usage = AiUsage.start()) { // 형식 오류로 다시 물은 호출까지 포함해 센다
            questions = generateValid(toPrompt(material), count, pageCount, doc.getId());
            cost = AiCost.from(usage);
            log.info("퀴즈 생성 documentId={} AI 호출 {}번, 토큰 {}+{}, {}ms", doc.getId(),
                    cost.getAiCalls(), cost.getInputTokens(), cost.getOutputTokens(), cost.getGenerationMs());
        }

        // AI 호출(수 초~수십 초)은 트랜잭션 밖에서 끝내고, 저장만 짧은 트랜잭션으로 묶는다 (퀴즈와 문제가 함께 저장되거나 함께 실패)
        Quiz quiz = tx.execute(status -> {
            Quiz saved = quizRepository.save(new Quiz(doc.getId(), userId, count, cost));
            List<QuizQuestion> rows = new ArrayList<>();
            for (int i = 0; i < questions.size(); i++) {
                DraftQuestion q = questions.get(i);
                rows.add(new QuizQuestion(saved, i + 1, q.question().strip(),
                        q.options().stream().map(String::strip).toList(),
                        q.answerIndex(), q.explanation().strip(), q.sourcePage(), q.hint().strip()));
            }
            questionRepository.saveAll(rows);
            return saved;
        });
        // 그룹 멤버들에게 "새 퀴즈" 알림 (위 트랜잭션은 이미 커밋됨)
        events.publishEvent(new QuizCreated(quiz.getId(), doc.getId(), userId, count));
        String nickname = userRepository.findById(userId).map(User::getNickname).orElse(null);
        return new QuizSummary(quiz.getId(), doc.getId(), doc.getFileName(), count, quiz.getCreatedAt(),
                nickname, null, 0);
    }

    // ── 목록 ──

    /** 문서의 퀴즈 목록 (최신순, 내 최고 점수 포함) */
    public List<QuizSummary> listByDocument(Long documentId, Long userId) {
        documentAccess.requireMember(documentId, userId);
        return withMyScores(quizRepository.findRowsByDocument(documentId), userId);
    }

    /** 그룹의 모든 문서의 퀴즈 목록 (그룹 화면 "퀴즈" 탭) */
    public List<QuizSummary> listByGroup(Long groupId, Long userId) {
        groupAccess.requireMember(groupId, userId);
        return withMyScores(quizRepository.findRowsByGroup(groupId), userId);
    }

    private List<QuizSummary> withMyScores(List<QuizRow> rows, Long userId) {
        if (rows.isEmpty()) return List.of();
        Map<Long, BestScore> best = attemptRepository.findBestScores(userId, rows.stream().map(QuizRow::id).toList())
                .stream().collect(Collectors.toMap(BestScore::quizId, Function.identity()));
        return rows.stream().map(r -> {
            BestScore b = best.get(r.id());
            return new QuizSummary(r.id(), r.documentId(), r.documentName(), r.questionCount(), r.createdAt(),
                    r.createdByNickname(), b == null ? null : b.bestScore(), b == null ? 0 : b.attemptCount());
        }).toList();
    }

    // ── 풀기 ──

    /**
     * 푸는 화면용 문제와 보기. 정답·해설·근거 페이지는 넣지 않는다.
     * 힌트도 넣지 않고 "힌트가 있는지"만 알려 준다. 이번 풀이에서 이미 요청한 힌트만 다시 채워 준다
     */
    public QuizView view(Long quizId, Long userId) {
        Quiz quiz = requireQuiz(quizId);
        Document doc = documentAccess.requireMember(quiz.getDocumentId(), userId);
        List<QuizQuestion> rows = questionRepository.findByQuizIdOrderByOrderNo(quizId);
        Map<Long, Integer> levels = hintService.pendingLevels(userId, rows.stream().map(QuizQuestion::getId).toList());
        List<QuestionView> questions = rows.stream()
                .map(q -> {
                    int level = levels.getOrDefault(q.getId(), 0);
                    // 글 힌트는 1단계를 받았을 때만 (예전 문제에 2단계만 받았으면 글 힌트가 없으니 null)
                    return new QuestionView(q.getId(), q.getOrderNo(), q.getQuestion(), q.getOptions(),
                            q.getHint() != null,
                            level >= 1 ? q.getHint() : null,
                            level >= 2 ? q.getSourcePage() : null);
                })
                .toList();
        return new QuizView(quiz.getId(), doc.getId(), doc.getFileName(), quiz.getQuestionCount(), questions);
    }

    /**
     * 제출과 채점. 고르지 않은 문제는 오답(selectedIndex null). 이 퀴즈에 없는 문제 id나 같은 문제를 두 번 보내면 400.
     * 채점 결과(시도 1줄 + 문제별 답 N줄)는 한 트랜잭션으로 저장한다.
     */
    public AttemptResult submit(Long quizId, Long userId, Map<Long, Integer> selected) {
        Quiz quiz = requireQuiz(quizId);
        documentAccess.requireMember(quiz.getDocumentId(), userId);
        List<QuizQuestion> questions = questionRepository.findByQuizIdOrderByOrderNo(quizId);
        Map<Long, QuizQuestion> byId = questions.stream().collect(Collectors.toMap(QuizQuestion::getId, Function.identity()));
        for (Long questionId : selected.keySet()) {
            if (!byId.containsKey(questionId)) {
                throw new InvalidRequestException("이 퀴즈에 없는 문제예요: " + questionId);
            }
        }

        // 점수는 힌트 사용과 상관없이 같다 (힌트는 "어디서 막혔는지" 표시만)
        int finalScore = (int) grade(questions, selected).stream().filter(QuestionResult::correct).count();
        record Saved(QuizAttempt attempt, List<QuestionResult> results) {
        }
        Saved saved = tx.execute(status -> {
            QuizAttempt attempt = attemptRepository.save(new QuizAttempt(quiz, userId, finalScore, questions.size()));
            // 이번 풀이에서 받은 힌트 기록을 이 제출에 묶고, 그 기록으로 문제별 힌트 단계를 표시한다
            Map<Long, Integer> hintLevels = hintService.attachPending(userId, byId.keySet(), attempt.getId());
            List<QuestionResult> results = grade(questions, selected, hintLevels);
            answerRepository.saveAll(results.stream()
                    .map(r -> new QuizAnswer(attempt, byId.get(r.questionId()), r.selectedIndex(), r.correct(),
                            r.hintLevel()))
                    .toList());
            return new Saved(attempt, results);
        });
        return new AttemptResult(saved.attempt().getId(), quizId, quiz.getDocumentId(), finalScore, questions.size(),
                saved.results());
    }

    /** 채점: 문제 순서대로 결과. 고르지 않았거나(요청에 없거나 null) 정답과 다르면 오답 */
    static List<QuestionResult> grade(List<QuizQuestion> questions, Map<Long, Integer> selected) {
        return grade(questions, selected, Map.of());
    }

    /** hintLevels: 문제별로 받은 힌트 단계 (점수 계산에는 쓰지 않고 결과에 표시만) */
    static List<QuestionResult> grade(List<QuizQuestion> questions, Map<Long, Integer> selected,
                                      Map<Long, Integer> hintLevels) {
        List<QuestionResult> results = new ArrayList<>();
        for (QuizQuestion q : questions) {
            Integer choice = selected.get(q.getId());
            boolean correct = choice != null && choice == q.getAnswerIndex();
            results.add(new QuestionResult(q.getId(), q.getOrderNo(), q.getQuestion(), q.getOptions(), choice,
                    q.getAnswerIndex(), correct, q.getExplanation(), q.getSourcePage(),
                    hintLevels.getOrDefault(q.getId(), 0)));
        }
        return results;
    }

    private Quiz requireQuiz(Long quizId) {
        return quizRepository.findById(quizId).orElseThrow(() -> new NotFoundException("퀴즈를 찾을 수 없어요"));
    }

    /** 제출 요청의 답 목록 → {문제 id: 고른 보기}. 같은 문제가 두 번 오면 400 */
    static Map<Long, Integer> toSelectionMap(List<Long> questionIds, List<Integer> selectedIndexes) {
        Map<Long, Integer> map = new HashMap<>();
        for (int i = 0; i < questionIds.size(); i++) {
            if (map.containsKey(questionIds.get(i))) {
                throw new InvalidRequestException("같은 문제의 답이 두 번 들어 있어요");
            }
            map.put(questionIds.get(i), selectedIndexes.get(i));
        }
        return map;
    }

    // ── 생성 내부 ──

    /** AI를 최대 2번 부른다. 두 번 다 형식이 틀리면 503 */
    private List<DraftQuestion> generateValid(String material, int count, int pageCount, long documentId) {
        String feedback = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            List<String> problems;
            QuizDraft draft = null;
            try {
                draft = ai.generate(material, count, pageCount, feedback);
                problems = QuizDraftValidator.problems(draft, count, pageCount);
            } catch (RuntimeException e) {
                // JSON으로 읽을 수 없는 응답, AI 공급자 오류 등
                log.warn("퀴즈 생성 AI 호출 실패 documentId={} attempt={}: {}", documentId, attempt, e.toString());
                problems = List.of("응답을 지정한 JSON 형식으로 읽을 수 없었다");
            }
            if (problems.isEmpty()) {
                return draft.questions().subList(0, count);
            }
            log.warn("퀴즈 형식 오류 documentId={} attempt={}: {}", documentId, attempt, problems);
            feedback = problems.stream().map(p -> "- " + p).collect(Collectors.joining("\n"));
        }
        throw new AiUnavailableException("퀴즈를 만들지 못했어요. 잠시 후 다시 시도해 주세요.");
    }

    /**
     * 문서 앞부분에만 몰리지 않게 조각을 고르게 고른다. 예: 조각 100개 중 12개 → 0, 8, 16, ... 번째.
     * 50자 미만 조각(슬라이드 제목 등)은 문제 재료가 되기 어려워 뺀다. 그런 조각뿐이면 전부를 후보로.
     */
    List<PageText> pickMaterial(long documentId, int count) {
        List<Integer> candidates = chunkRepository.findChunkIndexes(documentId, minChunkChars);
        if (candidates.isEmpty()) {
            candidates = chunkRepository.findChunkIndexes(documentId, 0);
        }
        int want = Math.min(MAX_MATERIAL_CHUNKS, count * 2 + 2);
        return chunkRepository.findByChunkIndexes(documentId, spread(candidates, want));
    }

    static List<Integer> spread(List<Integer> items, int want) {
        if (items.size() <= want) return items;
        List<Integer> picked = new ArrayList<>();
        for (int i = 0; i < want; i++) {
            picked.add(items.get((int) ((long) i * items.size() / want)));
        }
        return picked;
    }

    private static String toPrompt(List<PageText> material) {
        return material.stream()
                .map(c -> "[" + c.pageNumber() + "쪽]\n" + c.content())
                .collect(Collectors.joining("\n\n"));
    }
}
