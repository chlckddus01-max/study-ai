package com.studyai.backend.document;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 문서의 한 페이지 텍스트. → document_pages 테이블의 한 행.
 * 페이지 번호(pageNumber)는 나중에 AI 답변의 "출처 N쪽" 표시에 쓴다.
 */
@Entity
@Table(name = "document_pages",
        uniqueConstraints = @UniqueConstraint(columnNames = {"document_id", "page_number"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentPage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 여러 페이지(Many)가 한 문서(One)에 속한다.
    // DB에는 document_pages.document_id 컬럼(외래 키 → documents.id)으로 저장된다.
    // LAZY: 페이지를 조회할 때 문서까지 바로 읽지 않고, 실제로 꺼내 쓸 때 읽는다.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(name = "page_number", nullable = false)
    private int pageNumber;       // 1부터 시작하는 실제 PDF 페이지 번호

    @Column(nullable = false, columnDefinition = "text") // 길이 제한 없는 PostgreSQL text 타입
    private String content;

    public DocumentPage(Document document, int pageNumber, String content) {
        this.document = document;
        this.pageNumber = pageNumber;
        this.content = content;
    }
}
