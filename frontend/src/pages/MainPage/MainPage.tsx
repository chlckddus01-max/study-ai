import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { fetchLastStudy, fetchRecentDocuments, fetchRecentQuestions } from '../../api/mainApi'
import StatusBadge from '../../components/StatusBadge/StatusBadge'
import type { LastStudy, RecentDocument, RecentQuestion } from '../../types/api'
import { formatMonthDot, formatToday } from '../../utils/date'
import styles from './MainPage.module.css'

// 메인 화면 (DESIGN.md 5절, SCR-000). 데이터는 api/mainApi.ts의 함수로 가져온다.
function MainPage() {
  // useState: 화면이 기억하는 값. 값을 바꾸면(setXxx) React가 화면을 다시 그린다.
  // 처음엔 데이터가 없으므로 null / 빈 배열로 시작한다.
  const [lastStudy, setLastStudy] = useState<LastStudy | null>(null)
  const [documents, setDocuments] = useState<RecentDocument[]>([])
  const [questions, setQuestions] = useState<RecentQuestion[]>([])

  // useEffect(함수, []): 화면이 처음 나타난 뒤 한 번 실행. 데이터 불러오기에 쓴다.
  // (나중에 TanStack Query를 도입하면 이 부분이 useQuery로 바뀐다)
  useEffect(() => {
    fetchLastStudy().then(setLastStudy)
    fetchRecentDocuments().then(setDocuments)
    fetchRecentQuestions().then(setQuestions)
  }, [])

  return (
    <div className={styles.page}>
      {/* 1. 머리말 */}
      <header>
        <p className={styles.date}>{formatToday()}</p>
        <h1 className={styles.title}>오늘도 이어서 공부해 볼까요?</h1>
      </header>

      {/* 2. 이어서 공부하기: 데이터가 오기 전(null)에는 그리지 않는다 */}
      {lastStudy && (
        <section className={styles.continue}>
          <div className={styles.continueText}>
            <p className={styles.continueMeta}>마지막으로 공부한 문서 · {lastStudy.groupName}</p>
            <p className={styles.continueDoc}>{lastStudy.documentName}</p>
            <p className={styles.continueQuestion}>“{lastStudy.lastQuestion}”</p>
          </div>
          <Link to={`/documents/${lastStudy.documentId}`} className={styles.continueButton}>
            이어서 질문하기 →
          </Link>
        </section>
      )}

      {/* 3. 최근 문서 / 최근 질문 */}
      <div className={styles.columns}>
        <section>
          <h2 className={styles.sectionTitle}>최근 문서</h2>
          <ul className={styles.list}>
            {documents.map((doc) => {
              const content = (
                <>
                  <div className={styles.rowText}>
                    <p className={styles.rowMain}>{doc.fileName}</p>
                    <p className={styles.rowSub}>
                      {doc.groupName} · {formatMonthDot(doc.uploadedAt)}
                    </p>
                  </div>
                  <StatusBadge status={doc.status} />
                </>
              )

              // 완료된 문서만 클릭 가능 (처리 중·실패는 링크 없이 표시만)
              return (
                <li key={doc.id}>
                  {doc.status === 'DONE' ? (
                    <Link to={`/documents/${doc.id}`} className={`${styles.row} ${styles.clickable}`}>
                      {content}
                    </Link>
                  ) : (
                    <div className={styles.row}>{content}</div>
                  )}
                </li>
              )
            })}
          </ul>
        </section>

        <section>
          <h2 className={styles.sectionTitle}>최근 질문</h2>
          <ul className={styles.list}>
            {/* 같은 문서에 질문이 여러 개일 수 있어서 documentId만으로는 key가 겹친다 → index를 함께 사용 */}
            {questions.map((q, index) => (
              <li key={`${q.documentId}-${index}`}>
                <Link to={`/documents/${q.documentId}`} className={`${styles.row} ${styles.clickable}`}>
                  <div className={styles.rowText}>
                    <p className={styles.rowMain}>{q.question}</p>
                    <p className={styles.rowSub}>{q.documentName}</p>
                  </div>
                </Link>
              </li>
            ))}
          </ul>
        </section>
      </div>

      {/* 4. 학습 현황 자리 */}
      <section className={styles.placeholder}>학습 현황 · 3순위 단계에서 추가 예정</section>
    </div>
  )
}

export default MainPage
