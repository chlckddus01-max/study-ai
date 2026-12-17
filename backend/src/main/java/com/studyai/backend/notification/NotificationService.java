package com.studyai.backend.notification;

import com.studyai.backend.common.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    static final int PAGE_SIZE = 20;
    static final int KEEP_DAYS = 30;

    private final NotificationRepository repository;

    /**
     * 알림 저장. REQUIRES_NEW: 원래 작업의 트랜잭션은 이미 커밋됐으므로(AFTER_COMMIT) 새 트랜잭션을 따로 연다.
     * (커밋 후 단계에서는 원래 트랜잭션에 더 쓸 수 없다)
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveAll(List<Notification> list) {
        repository.saveAll(list);
    }

    /**
     * 내 알림 최신순 20개. cursor: 이전 페이지 마지막 알림의 id (그보다 오래된 것부터).
     * 커서 방식은 OFFSET과 달리 새 알림이 생겨도 다음 페이지가 밀리지 않고, 뒤 페이지도 인덱스로 바로 찾는다.
     */
    @Transactional(readOnly = true)
    public NotificationPage list(Long userId, Long cursor) {
        Limit limit = Limit.of(PAGE_SIZE + 1); // 하나 더 읽어서 다음 페이지가 있는지 안다
        List<Notification> rows = cursor == null
                ? repository.findByUserIdOrderByIdDesc(userId, limit)
                : repository.findByUserIdAndIdLessThanOrderByIdDesc(userId, cursor, limit);
        boolean hasMore = rows.size() > PAGE_SIZE;
        List<NotificationResponse> items = rows.stream().limit(PAGE_SIZE).map(NotificationResponse::from).toList();
        Long nextCursor = hasMore ? items.getLast().id() : null;
        return new NotificationPage(items, nextCursor);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return repository.countByUserIdAndReadFalse(userId);
    }

    /** 읽음 처리. 남의 알림은 있는지조차 알려 주지 않게 404 */
    @Transactional
    public NotificationResponse markRead(Long userId, Long id) {
        Notification n = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("알림을 찾을 수 없어요"));
        n.markRead();
        return NotificationResponse.from(n);
    }

    public int markAllRead(Long userId) {
        return repository.markAllRead(userId);
    }

    /**
     * 30일 지난 알림 삭제. 매일 새벽 4시(한국 시간).
     * Render 무료 서버는 요청이 없으면 잠들어 이 시각을 놓칠 수 있어서, 서버가 켜질 때도 한 번 실행한다
     */
    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    @EventListener(ApplicationReadyEvent.class)
    public void deleteOldOnSchedule() {
        try {
            deleteOld(LocalDateTime.now());
        } catch (RuntimeException e) {
            log.warn("오래된 알림 삭제 실패: {}", e.toString()); // 다음 날 다시 시도된다
        }
    }

    /** now 기준 30일보다 오래된 알림을 지우고 개수를 돌려준다 (테스트에서 시각을 넣어 부른다) */
    public int deleteOld(LocalDateTime now) {
        int deleted = repository.deleteCreatedBefore(now.minusDays(KEEP_DAYS));
        if (deleted > 0) {
            log.info("{}일 지난 알림 {}개 삭제", KEEP_DAYS, deleted);
        }
        return deleted;
    }

    public record NotificationPage(List<NotificationResponse> items, Long nextCursor) {
    }
}
