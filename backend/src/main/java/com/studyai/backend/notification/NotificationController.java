package com.studyai.backend.notification;

import com.studyai.backend.auth.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 내 알림. 모두 로그인한 본인 것만 다룬다 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService service;

    /** 최신순 20개씩. 다음 페이지는 ?cursor={nextCursor} */
    @GetMapping
    public NotificationService.NotificationPage list(@AuthenticationPrincipal AuthUser user,
                                                     @RequestParam(required = false) Long cursor) {
        return service.list(user.id(), cursor);
    }

    /** 화면이 60초마다 부르는 가벼운 API: COUNT 한 번 (user_id, is_read 인덱스) */
    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal AuthUser user) {
        return Map.of("count", service.unreadCount(user.id()));
    }

    @PostMapping("/{id}/read")
    public NotificationResponse read(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return service.markRead(user.id(), id);
    }

    @PostMapping("/read-all")
    public Map<String, Integer> readAll(@AuthenticationPrincipal AuthUser user) {
        return Map.of("updated", service.markAllRead(user.id()));
    }
}
