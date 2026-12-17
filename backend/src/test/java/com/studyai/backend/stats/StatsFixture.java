package com.studyai.backend.stats;

import com.studyai.backend.chat.ChatHistoryService;
import com.studyai.backend.document.Document;
import com.studyai.backend.document.DocumentRepository;
import com.studyai.backend.quiz.Quiz;
import com.studyai.backend.quiz.QuizQuestion;
import com.studyai.backend.quiz.QuizQuestionRepository;
import com.studyai.backend.quiz.QuizRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 학습 현황 테스트용 데이터 만들기: 문서·퀴즈(문제 i의 정답은 보기 i % 4)·질문 */
@Component
@RequiredArgsConstructor
class StatsFixture {

    private final DocumentRepository documentRepository;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository questionRepository;
    private final ChatHistoryService historyService;

    Long document(String fileName, Long userId, Long groupId) {
        return documentRepository.save(Document.uploaded(fileName, userId, groupId)).getId();
    }

    /** 문제 count개짜리 퀴즈. 문제 id 목록을 돌려준다 (순서대로) */
    record QuizIds(Long quizId, List<Long> questionIds) {
    }

    QuizIds quiz(Long documentId, Long createdBy, int count) {
        Quiz quiz = quizRepository.save(new Quiz(documentId, createdBy, count, null));
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ids.add(questionRepository.save(new QuizQuestion(quiz, i + 1, "문제 " + (i + 1),
                    List.of("가", "나", "다", "라"), i % 4, "해설 " + (i + 1), i + 1, "힌트 " + (i + 1))).getId());
        }
        return new QuizIds(quiz.getId(), ids);
    }

    void ask(Long documentId, Long userId, String question) {
        historyService.saveQuestion(documentId, userId, question);
    }
}
