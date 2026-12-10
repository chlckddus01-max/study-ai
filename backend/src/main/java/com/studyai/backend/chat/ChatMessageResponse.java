package com.studyai.backend.chat;

import java.time.LocalDateTime;
import java.util.List;

/** 채팅 기록 한 줄. sources는 답변에만 있다 (질문은 null) */
public record ChatMessageResponse(
        Long id,
        ChatRole role,
        String content,
        List<Integer> sources,
        LocalDateTime createdAt
) {
    public static ChatMessageResponse from(ChatMessage m) {
        return new ChatMessageResponse(m.getId(), m.getRole(), m.getContent(), m.getSources(), m.getCreatedAt());
    }
}
