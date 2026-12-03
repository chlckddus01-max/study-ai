package com.studyai.backend.document;

/** 문서 처리 상태. DB에는 문자열("PROCESSING" 등)로 저장된다. */
public enum DocumentStatus {
    PROCESSING, // 업로드됨, 텍스트 추출 중
    DONE,       // 추출 완료
    FAILED      // 추출 실패 (깨진 파일, 글자 없는 스캔본 등)
}
