package com.studyai.backend.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 알림 한 건 → notifications.
 * type은 enum 대신 문자열 칸으로 둔다: Hibernate가 enum 칸에 "이 값들만 허용" 제약(CHECK)을 만들고
 * ddl-auto가 그 제약을 고치지 않아, 나중에 알림 종류를 늘릴 때 저장이 거부되기 때문 (퀴즈 힌트에서 겪은 문제)
 */
@Entity
@Table(name = "notifications",
        indexes = @Index(name = "idx_notifications_user_read", columnList = "user_id, is_read"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;             // 받는 사람

    @Column(nullable = false, length = 40)
    private String type;             // NotificationType 이름 (DOCUMENT_UPLOADED 등)

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @Column(nullable = false, length = 300)
    private String link;             // 누르면 이동할 화면 주소 (예: /documents/12)

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public Notification(Long userId, NotificationType type, String title, String body, String link) {
        this.userId = userId;
        this.type = type.name();
        this.title = title;
        this.body = body;
        this.link = link;
        this.createdAt = LocalDateTime.now();
    }

    void markRead() {
        this.read = true;
    }
}
