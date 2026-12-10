package com.studyai.backend.chat;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 채팅 기록 저장·조회. 권한 확인(문서가 속한 그룹의 멤버인지)은 부르는 쪽(컨트롤러)이 먼저 한다 */
@Service
@RequiredArgsConstructor
public class ChatHistoryService {

    static final int HISTORY_LIMIT = 50;

    private final ChatMessageRepository repository;

    public void saveQuestion(Long documentId, Long userId, String question) {
        repository.save(ChatMessage.question(documentId, userId, question));
    }

    public void saveAnswer(Long documentId, Long userId, String answer, List<Integer> sources) {
        repository.save(ChatMessage.answer(documentId, userId, answer, sources));
    }

    /** 내 대화 최근 50개를 오래된 순으로 (화면에서 위→아래로 그대로 그리게) */
    public List<ChatMessageResponse> history(Long documentId, Long userId) {
        List<ChatMessage> latest = repository.findByDocumentIdAndUserIdOrderByIdDesc(
                documentId, userId, PageRequest.of(0, HISTORY_LIMIT));
        List<ChatMessageResponse> result = new ArrayList<>(latest.stream().map(ChatMessageResponse::from).toList());
        Collections.reverse(result); // 최신 50개를 가져온 뒤 순서만 뒤집는다
        return result;
    }
}
