package com.studyai.backend.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** AI 비용과 재사용(캐싱) 효과. 관리자만 (SecurityConfig: /api/admin/** → ROLE_ADMIN) */
@RestController
@RequiredArgsConstructor
public class AiUsageController {

    private final AiUsageQueryRepository repository;

    @GetMapping("/api/admin/ai-usage")
    public AiUsageReport usage() {
        return new AiUsageReport(repository.summaryUsage(), repository.quizUsage());
    }
}
