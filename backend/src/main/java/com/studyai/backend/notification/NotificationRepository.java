package com.studyai.backend.notification;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // 커서 페이징: "이 id보다 작은 것"부터 최신순으로 limit개. 첫 페이지는 커서 없이
    List<Notification> findByUserIdOrderByIdDesc(Long userId, Limit limit);

    List<Notification> findByUserIdAndIdLessThanOrderByIdDesc(Long userId, Long cursor, Limit limit);

    long countByUserIdAndReadFalse(Long userId);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    /** 모두 읽음: UPDATE 한 번 (알림을 하나씩 읽어 바꾸지 않는다). 바꾼 개수를 돌려준다 */
    @Transactional
    @Modifying
    @Query("UPDATE Notification n SET n.read = true WHERE n.userId = :userId AND n.read = false")
    int markAllRead(@Param("userId") Long userId);

    @Transactional
    @Modifying
    @Query("DELETE FROM Notification n WHERE n.createdAt < :before")
    int deleteCreatedBefore(@Param("before") LocalDateTime before);
}
