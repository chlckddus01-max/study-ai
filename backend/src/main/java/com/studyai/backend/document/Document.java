package com.studyai.backend.document;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 업로드된 PDF 한 개. → documents 테이블의 한 행.
 * (Spring AI에도 org.springframework.ai.document.Document가 있으니 import할 때 주의)
 */
@Entity
@Table(name = "documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 객체를 만들 때 쓰는 기본 생성자. 직접 쓰지 못하게 protected
public class Document {

    /** 로그인 붙기 전까지 쓰는 고정 값 */
    public static final long DEFAULT_USER_ID = 1L;
    public static final long DEFAULT_GROUP_ID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // PostgreSQL이 1, 2, 3… 자동 증가
    private Long id;

    @Column(nullable = false)
    private String fileName;      // 사용자가 올린 원래 파일명

    private String storedPath;    // 서버에 저장된 경로 (uploads/…). 파일 저장 전 잠깐 null

    @Enumerated(EnumType.STRING)  // 숫자(0,1,2) 대신 이름으로 저장 → enum 순서를 바꿔도 안전
    @Column(nullable = false, length = 20)
    private DocumentStatus status;

    private Integer pageCount;    // 추출 전에는 null

    private String errorMessage;  // FAILED일 때 화면에 보여 줄 이유

    @Column(nullable = false)
    private LocalDateTime uploadedAt;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long groupId;

    public static Document uploaded(String fileName) {
        Document doc = new Document();
        doc.fileName = fileName;
        doc.status = DocumentStatus.PROCESSING;
        doc.uploadedAt = LocalDateTime.now();
        doc.userId = DEFAULT_USER_ID;
        doc.groupId = DEFAULT_GROUP_ID;
        return doc;
    }

    public void storedAt(String storedPath) {
        this.storedPath = storedPath;
    }

    public void markDone(int pageCount) {
        this.status = DocumentStatus.DONE;
        this.pageCount = pageCount;
        this.errorMessage = null;
    }

    public void markFailed(String errorMessage) {
        this.status = DocumentStatus.FAILED;
        this.errorMessage = errorMessage;
    }
}
