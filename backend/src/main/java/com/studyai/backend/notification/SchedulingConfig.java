package com.studyai.backend.notification;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** @Scheduled(정해진 시각에 메서드 실행)를 켠다. 지금은 오래된 알림 삭제 하나뿐 */
@Configuration
@EnableScheduling
class SchedulingConfig {
}
