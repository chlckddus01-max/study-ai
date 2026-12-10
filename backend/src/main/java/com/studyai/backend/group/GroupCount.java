package com.studyai.backend.group;

/** 그룹별 개수 집계 결과 (JPQL의 SELECT new ...로 바로 담는다) */
public record GroupCount(Long groupId, long count) {
}
