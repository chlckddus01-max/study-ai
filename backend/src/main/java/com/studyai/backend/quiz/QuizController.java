package com.studyai.backend.quiz;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentAccess;
import com.studyai.backend.quiz.QuizResponses.AttemptResult;
import com.studyai.backend.quiz.QuizResponses.HintResponse;
import com.studyai.backend.quiz.QuizResponses.SourceHintResponse;
import com.studyai.backend.quiz.QuizResponses.QuizSummary;
import com.studyai.backend.quiz.QuizResponses.QuizView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 퀴즈 API. 모두 "문서가 속한 그룹의 멤버"만 쓸 수 있다 */
@RestController
@RequiredArgsConstructor
public class QuizController {

    private final QuizService quizService;
    private final QuizHintService hintService;
    private final DocumentAccess documentAccess;

    /** 퀴즈 만들기. AI를 부르므로 수 초~수십 초 걸린다. 문제 수 기본 5, 최대 10 */
    @PostMapping("/api/documents/{documentId}/quizzes")
    @ResponseStatus(HttpStatus.CREATED)
    public QuizSummary create(@AuthenticationPrincipal AuthUser user, @PathVariable Long documentId,
                              @Valid @RequestBody(required = false) CreateQuizRequest request) {
        Document doc = documentAccess.requireMember(documentId, user.id());
        int count = request == null || request.count() == null ? 5 : request.count();
        return quizService.create(doc, user.id(), count);
    }

    /** 이 문서의 퀴즈 목록 (최신순, 내 최고 점수 포함) */
    @GetMapping("/api/documents/{documentId}/quizzes")
    public List<QuizSummary> listByDocument(@AuthenticationPrincipal AuthUser user, @PathVariable Long documentId) {
        return quizService.listByDocument(documentId, user.id());
    }

    /** 그룹의 모든 문서 퀴즈 (그룹 화면 "퀴즈" 탭) */
    @GetMapping("/api/groups/{groupId}/quizzes")
    public List<QuizSummary> listByGroup(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId) {
        return quizService.listByGroup(groupId, user.id());
    }

    /** 문제와 보기. 정답·해설은 들어 있지 않다 (개발자 도구로 응답을 봐도 정답을 알 수 없게) */
    @GetMapping("/api/quizzes/{quizId}")
    public QuizView view(@AuthenticationPrincipal AuthUser user, @PathVariable Long quizId) {
        return quizService.view(quizId, user.id());
    }

    /** 제출 → 채점 결과, 정답, 해설, 근거 페이지. 여러 번 제출할 수 있다(다시 풀기) */
    @PostMapping("/api/quizzes/{quizId}/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    public AttemptResult submit(@AuthenticationPrincipal AuthUser user, @PathVariable Long quizId,
                                @Valid @RequestBody SubmitRequest request) {
        List<AnswerRequest> answers = request.answers();
        return quizService.submit(quizId, user.id(), QuizService.toSelectionMap(
                answers.stream().map(AnswerRequest::questionId).toList(),
                answers.stream().map(AnswerRequest::selectedIndex).toList()));
    }

    /**
     * 1단계 글 힌트. 퀴즈 조회 응답에 넣지 않고 따로 받는다 → 서버가 "누가 어느 문제에서 힌트를 봤는지" 기록할 수 있다.
     * 힌트가 없는 예전 문제는 404 (AI를 새로 부르지 않는다. 화면은 2단계만 보여 준다)
     */
    @PostMapping("/api/quizzes/{quizId}/questions/{questionId}/hint")
    public HintResponse hint(@AuthenticationPrincipal AuthUser user, @PathVariable Long quizId,
                             @PathVariable Long questionId) {
        return hintService.hint(quizId, questionId, user.id());
    }

    /** 2단계 근거 페이지 번호. 정답은 알려 주지 않고 "어디를 다시 읽으면 되는지"만 */
    @PostMapping("/api/quizzes/{quizId}/questions/{questionId}/source-hint")
    public SourceHintResponse sourceHint(@AuthenticationPrincipal AuthUser user, @PathVariable Long quizId,
                                         @PathVariable Long questionId) {
        return hintService.sourceHint(quizId, questionId, user.id());
    }

    public record SubmitRequest(@NotNull(message = "answers가 필요해요") List<@Valid @NotNull AnswerRequest> answers) {
    }

    /** selectedIndex: 고른 보기 0~3. 고르지 않았으면 null */
    public record AnswerRequest(
            @NotNull(message = "questionId가 필요해요") Long questionId,
            @Min(value = 0, message = "보기 번호는 0~3이에요") @Max(value = 3, message = "보기 번호는 0~3이에요")
            Integer selectedIndex) {
    }

    public record CreateQuizRequest(
            @Min(value = 1, message = "문제 수는 1~10개로 정해 주세요")
            @Max(value = 10, message = "문제 수는 1~10개로 정해 주세요")
            Integer count) {
    }
}
