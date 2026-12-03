package com.studyai.backend.storage;

import com.studyai.backend.document.Document;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * PDF를 PostgreSQL(document_files.content, bytea)에 저장하는 구현체.
 * 무료 배포(Render)는 서버를 재시작하면 디스크가 초기화되므로, 파일을 DB(Neon)에 둔다.
 * 단점: DB 용량(Neon 무료 1GB)을 쓴다 → 업로드 제한 10MB. 사용자가 늘면 S3 같은 객체 저장소 구현체로 교체.
 */
@Service
@RequiredArgsConstructor
public class DbStorageService implements StorageService {

    private final DocumentFileRepository fileRepository;

    @Override
    public void save(Document document, byte[] content) {
        fileRepository.save(new DocumentFile(document, content));
    }

    @Override
    public Optional<byte[]> load(Long documentId) {
        return fileRepository.findByDocumentId(documentId).map(DocumentFile::getContent);
    }
}
