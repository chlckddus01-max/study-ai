package com.studyai.backend.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 문서 채팅 메시지 한 개 → chat_messages 테이블. 대화는 사용자별이다 (같은 문서라도 내 대화만 보인다).
 * <p>
 * 질문(USER)은 받자마자 저장하고, 답변(ASSISTANT)은 스트림이 끝까지 와서 출처가 정해졌을 때 저장한다.
 * 문서·사용자는 Document.groupId처럼 id 값만 갖는다 (메시지를 읽을 때 문서 엔티티까지 필요하지 않아서).
 */
@Entity
@Table(name = "chat_messages", indexes = {
        // "이 문서에서 내 대화" (기록 화면), "내 최근 질문" (메인 화면) 조회용
        @Index(name = "idx_chat_messages_user_document", columnList = "user_id, document_id, id"),
        @Index(name = "idx_chat_messages_user_role", columnList = "user_id, role, id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ChatRole role;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    // AI 답변의 출처 페이지 번호 [3, 5]. 질문은 null
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Integer> sources;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private ChatMessage(Long documentId, Long userId, ChatRole role, String content, List<Integer> sources) {
        this.documentId = documentId;
        this.userId = userId;
        this.role = role;
        this.content = content;
        this.sources = sources;
        this.createdAt = LocalDateTime.now();
    }

    public static ChatMessage question(Long documentId, Long userId, String content) {
        return new ChatMessage(documentId, userId, ChatRole.USER, content, null);
    }

    public static ChatMessage answer(Long documentId, Long userId, String content, List<Integer> sources) {
        return new ChatMessage(documentId, userId, ChatRole.ASSISTANT, content, sources);
    }
}
