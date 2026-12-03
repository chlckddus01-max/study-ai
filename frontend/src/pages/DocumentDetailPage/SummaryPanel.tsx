import type { DocumentSummary } from '../../types/api'
import styles from './SummaryPanel.module.css'

type SummaryPanelProps = {
  summary: DocumentSummary | null
  isLoading: boolean
  error: string | null
  onRetry: () => void // 실패했을 때 "다시 시도" 버튼
}

// 오른쪽 영역의 요약 화면. 데이터를 직접 가져오지 않고, 부모(DocumentDetailPage)가 준 값만 그린다.
// (요청은 부모가 "요약 보기" 버튼을 누를 때 한 번만 보낸다 → 이 컴포넌트는 보여 주기만 담당)
function SummaryPanel({ summary, isLoading, error, onRetry }: SummaryPanelProps) {
  return (
    <section className={styles.panel}>
      <p className={styles.aiName}>
        study<span className={styles.aiDot}>·</span>ai 요약
      </p>

      {/* 세 가지 상태 중 하나만 보인다: 로딩 중 / 실패 / 완료 */}
      {isLoading && (
        <div className={styles.loading} role="status">
          <p className={styles.loadingText}>AI가 문서를 읽고 요약하고 있어요…</p>
          <p className={styles.loadingSub}>긴 문서는 나눠서 읽느라 1분 정도 걸릴 수 있어요</p>
          {/* 내용 자리를 미리 보여 주는 회색 막대 (스켈레톤). 깜박이며 "불러오는 중"임을 알린다 */}
          <div className={styles.skeleton} style={{ width: '92%' }} />
          <div className={styles.skeleton} style={{ width: '78%' }} />
          <div className={styles.skeleton} style={{ width: '85%' }} />
        </div>
      )}

      {!isLoading && error && (
        <div className={styles.error}>
          <p>{error}</p>
          <button type="button" className={styles.retryButton} onClick={onRetry}>
            다시 시도
          </button>
        </div>
      )}

      {!isLoading && !error && summary && (
        <>
          <h2 className={styles.heading}>핵심 요약</h2>
          <ul className={styles.summaryList}>
            {summary.summary.map((line, i) => (
              // 요약 줄은 순서가 바뀌지 않고 id도 없어서 index를 key로 써도 괜찮다
              <li key={i}>{line}</li>
            ))}
          </ul>

          {summary.concepts.length > 0 && (
            <>
              <h2 className={styles.heading}>주요 개념</h2>
              {/* dl/dt/dd: "용어 - 설명" 목록을 나타내는 HTML 태그 */}
              <dl className={styles.concepts}>
                {summary.concepts.map((c) => (
                  <div key={c.name} className={styles.concept}>
                    <dt className={styles.conceptName}>{c.name}</dt>
                    <dd className={styles.conceptDesc}>{c.description}</dd>
                  </div>
                ))}
              </dl>
            </>
          )}

          <p className={styles.meta}>
            {summary.chunkCount > 1
              ? `문서를 ${summary.chunkCount}부분으로 나눠 읽고 합친 요약이에요`
              : '문서 전체를 한 번에 읽은 요약이에요'}
          </p>
        </>
      )}
    </section>
  )
}

export default SummaryPanel
