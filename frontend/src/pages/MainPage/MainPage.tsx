import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { fetchContinueStudy, fetchRecentDocuments, fetchRecentQuestions } from '../../api/mainApi'
import StatusBadge from '../../components/StatusBadge/StatusBadge'
import type { RecentDocument, RecentQuestion } from '../../types/api'
import { formatMonthDot, formatToday } from '../../utils/date'
import styles from './MainPage.module.css'

// 메인 화면 (DESIGN.md 5절, SCR-000). 데이터는 api/mainApi.ts의 함수로 가져온다.
function MainPage() {
  // useState: 화면이 기억하는 값. 값을 바꾸면(setXxx) React가 화면을 다시 그린다.
  // 처음엔 데이터가 없으므로 null / 빈 배열로 시작한다.
  const [lastStudy, setLastStudy] = useState<RecentQuestion | null>(null)
  const [documents, setDocuments] = useState<RecentDocument[]>([])
  const [questions, setQuestions] = useState<RecentQuestion[]>([])
  // 세 요청이 모두 끝났는지. 끝나기 전에는 "아직 없어요" 문구를 보여 주지 않는다 (잠깐 깜박이지 않게)
  const [isLoaded, setIsLoaded] = useState(false)

  // useEffect(함수, []): 화면이 처음 나타난 뒤 한 번 실행. 데이터 불러오기에 쓴다.
  // (나중에 TanStack Query를 도입하면 이 부분이 useQuery로 바뀐다)
  useEffect(() => {
    let ignore = false
    // Promise.all: 세 요청을 동시에 보내고, 셋 다 끝나면 then. 하나라도 실패하면 catch
    // 실패해도 화면은 빈 상태로 보여 준다 (401이면 apiFetch가 이미 로그인 화면으로 보낸다)
    Promise.all([fetchContinueStudy(), fetchRecentDocuments(), fetchRecentQuestions()])
      .then(([last, docs, recent]) => {
        if (ignore) return
        setLastStudy(last)
        setDocuments(docs)
        setQuestions(recent)
      })
      .catch(() => {})
      .finally(() => {
        if (!ignore) setIsLoaded(true)
      })
    return () => {
      ignore = true
    }
  }, [])

  return (
    <div className={styles.page}>
      {/* 1. 머리말 */}
      <header>
        <p className={styles.date}>{formatToday()}</p>
        <h1 className={styles.title}>오늘도 이어서 공부해 볼까요?</h1>
      </header>

      {/* 2. 이어서 공부하기: 마지막 질문이 있으면 그 문서로, 없으면 시작 안내 */}
      {lastStudy && (
        <section className={styles.continue}>
          <div className={styles.continueText}>
            <p className={styles.continueMeta}>마지막으로 공부한 문서 · {lastStudy.groupName}</p>
            <p className={styles.continueDoc}>{lastStudy.documentName}</p>
            <p className={styles.continueQuestion}>“{lastStudy.question}”</p>
          </div>
          <Link to={`/documents/${lastStudy.documentId}`} className={styles.continueButton}>
            이어서 질문하기 →
          </Link>
        </section>
      )}
      {isLoaded && !lastStudy && (
        <section className={styles.continueEmpty}>
          <p className={styles.continueEmptyTitle}>아직 공부한 문서가 없어요</p>
          <p className={styles.continueEmptyText}>
            {documents.length > 0
              ? '아래 최근 문서를 열고 AI에게 궁금한 점을 물어보세요.'
              : '왼쪽 메뉴에서 그룹을 만들거나 초대 코드로 참여한 뒤, 그룹에 PDF를 올려 보세요.'}
          </p>
        </section>
      )}

      {/* 3. 최근 문서 / 최근 질문 */}
      <div className={styles.columns}>
        <section>
          <h2 className={styles.sectionTitle}>최근 문서</h2>
          <ul className={styles.list}>
            {/* 비었을 때 안내도 목록의 한 줄처럼 (제목 아래 먹색 선 밑에 나오게) */}
            {isLoaded && documents.length === 0 && (
              <li className={styles.empty}>아직 올라온 문서가 없어요. 그룹에 PDF를 올려 보세요.</li>
            )}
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
            {isLoaded && questions.length === 0 && (
              <li className={styles.empty}>아직 한 질문이 없어요. 문서를 열고 궁금한 점을 물어보세요.</li>
            )}
            {/* 같은 문서에 질문이 여러 개일 수 있어서 documentId만으로는 key가 겹친다 → index를 함께 사용 */}
            {questions.map((q, index) => (
              <li key={`${q.documentId}-${index}`}>
                <Link to={`/documents/${q.documentId}`} className={`${styles.row} ${styles.clickable}`}>
                  <div className={styles.rowText}>
                    <p className={styles.rowMain}>{q.question}</p>
                    <p className={styles.rowSub}>
                      {q.documentName} · {formatMonthDot(q.askedAt)}
                    </p>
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
