package com.studyai.backend.document;

/** 문서 처리 상태. DB에는 문자열("PROCESSING" 등)로 저장된다. */
public enum DocumentStatus {
    PROCESSING, // 텍스트 추출·임베딩 중
    DONE,       // 임베딩까지 완료
    FAILED      // 실패 (깨진 파일, 스캔본, 임베딩 오류 등)
}
