package com.studyai.backend.storage;

import com.studyai.backend.document.Document;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 원본 PDF 바이트. → document_files 테이블 (문서 하나에 파일 하나).
 * documents 테이블과 분리한 이유: 문서 목록을 조회할 때 수 MB짜리 파일 데이터까지 읽지 않도록.
 */
@Entity
@Table(name = "document_files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, unique = true)
    private Document document;

    // PostgreSQL bytea: 바이너리를 행 안에 저장 (최대 1GB, 여기서는 10MB 제한)
    // @Lob을 쓰지 않는 이유: PostgreSQL에서 @Lob byte[]는 별도 Large Object(oid)로 저장돼 관리가 번거롭다
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] content;

    @Column(nullable = false)
    private long size;

    public DocumentFile(Document document, byte[] content) {
        this.document = document;
        this.content = content;
        this.size = content.length;
    }
}
