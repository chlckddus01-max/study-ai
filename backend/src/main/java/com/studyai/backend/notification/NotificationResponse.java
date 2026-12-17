package com.studyai.backend.notification;

import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * createdAt은 시간대(+09:00, Z 등)를 붙여 보낸다. DB의 LocalDateTime은 서버 시간대 기준인데,
 * 운영 서버(Render)는 UTC라서 시간대 없이 보내면 브라우저가 한국 시간으로 읽어 "9시간 전"처럼 보이기 때문
 */
public record NotificationResponse(Long id, String type, String title, String body, String link, boolean read,
                                   OffsetDateTime createdAt) {

    static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLink(), n.isRead(),
                n.getCreatedAt().atZone(ZoneId.systemDefault()).toOffsetDateTime());
    }
}
