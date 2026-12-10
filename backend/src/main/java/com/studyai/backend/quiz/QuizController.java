package com.studyai.backend.quiz;

import com.studyai.backend.auth.AuthUser;
import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentAccess;
import com.studyai.backend.quiz.QuizResponses.QuizSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 퀴즈 API. 모두 "문서가 속한 그룹의 멤버"만 쓸 수 있다 */
@RestController
@RequiredArgsConstructor
public class QuizController {

    private final QuizService quizService;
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

    public record CreateQuizRequest(
            @Min(value = 1, message = "문제 수는 1~10개로 정해 주세요")
            @Max(value = 10, message = "문제 수는 1~10개로 정해 주세요")
            Integer count) {
    }
}
