package com.studyai.backend.storage;

import com.studyai.backend.document.Document;

import java.util.Optional;

/**
 * 원본 PDF 파일을 어디에 저장할지 감춘 인터페이스.
 * 서비스 코드는 이 인터페이스만 알고, 실제 저장 위치(DB, 로컬 폴더, S3 …)는 구현체가 정한다.
 * 저장 위치를 바꿀 때는 구현체만 새로 만들면 된다. (지금: DbStorageService → Neon PostgreSQL)
 */
public interface StorageService {

    /** 문서의 원본 파일 저장 */
    void save(Document document, byte[] content);

    /** 문서의 원본 파일. 없으면 빈 Optional */
    Optional<byte[]> load(Long documentId);
}
