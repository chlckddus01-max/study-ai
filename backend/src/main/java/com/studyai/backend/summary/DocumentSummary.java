package com.studyai.backend.summary;

import com.studyai.backend.ai.AiCost;
import com.studyai.backend.document.Document;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 문서 요약 결과. → document_summaries 테이블. 문서 하나에 요약 하나(1:1).
 * 한 번 만들면 저장해 두고, 다시 요청하면 AI를 부르지 않고 이걸 돌려준다.
 */
@Entity
@Table(name = "document_summaries")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 문서 하나에 요약 하나. unique = true → document_id에 UNIQUE 제약 (같은 문서 요약이 두 번 저장되지 않게)
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, unique = true)
    private Document document;

    // 리스트를 PostgreSQL jsonb 컬럼 하나에 JSON 배열로 저장한다. (["…", "…"])
    // 줄마다 행을 만드는 별도 테이블보다 단순하고, 항상 통째로 읽고 쓰기 때문에 충분하다.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> summaryLines;   // 핵심 요약 3~5줄

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<KeyConcept> concepts;   // 주요 개념 [{name, description}]

    @Column(nullable = false)
    private int chunkCount;              // 몇 묶음으로 나눠 요약했는지 (1이면 한 번에)

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Embedded
    private AiCost cost;                 // 만드는 데 든 AI 호출·토큰·시간 (기록 도입 전 요약은 null)

    // 저장된 요약을 AI 없이 돌려준 횟수. 이 횟수 × cost.aiCalls 만큼 AI 호출을 아낀 것.
    // 기존 행이 있는 테이블에 NOT NULL 컬럼을 추가하려면 DEFAULT가 있어야 해서 columnDefinition으로 지정
    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int reuseCount;

    public DocumentSummary(Document document, List<String> summaryLines, List<KeyConcept> concepts, int chunkCount,
                           AiCost cost) {
        this.document = document;
        this.summaryLines = summaryLines;
        this.concepts = concepts;
        this.chunkCount = chunkCount;
        this.cost = cost;
        this.createdAt = LocalDateTime.now();
    }
}
