import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { fetchContinueStudy, fetchRecentDocuments, fetchRecentQuestions } from '../../api/mainApi'
import { fetchWeekly } from '../../api/statsApi'
import { Skeleton, SkeletonRows, WakeNotice } from '../../components/Loading/Loading'
import StatusBadge from '../../components/StatusBadge/StatusBadge'
import type { RecentDocument, RecentQuestion, WeeklySummary } from '../../types/api'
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
  const [weekly, setWeekly] = useState<WeeklySummary | null>(null)

  // useEffect(함수, []): 화면이 처음 나타난 뒤 한 번 실행. 데이터 불러오기에 쓴다.
  // (나중에 TanStack Query를 도입하면 이 부분이 useQuery로 바뀐다)
  useEffect(() => {
    let ignore = false
    // Promise.all: 네 요청을 동시에 보내고, 넷 다 끝나면 then. 하나라도 실패하면 catch
    // 실패해도 화면은 빈 상태로 보여 준다 (401이면 apiFetch가 이미 로그인 화면으로 보낸다)
    Promise.all([fetchContinueStudy(), fetchRecentDocuments(), fetchRecentQuestions(), fetchWeekly()])
      .then(([last, docs, recent, week]) => {
        if (ignore) return
        setLastStudy(last)
        setDocuments(docs)
        setQuestions(recent)
        setWeekly(week)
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

      {/* 5초 넘게 응답이 없으면 "서버를 깨우는 중" 안내 */}
      <WakeNotice waiting={!isLoaded} />

      {/* 불러오는 중: 이어서 공부하기 카드 자리 */}
      {!isLoaded && (
        <div className={styles.continueSkeleton}>
          <Skeleton width="30%" height={12} />
          <Skeleton width="45%" height={18} />
          <Skeleton width="60%" height={14} />
        </div>
      )}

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
          {!isLoaded && <SkeletonRows rows={3} />}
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
          {!isLoaded && <SkeletonRows rows={2} />}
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

      {/* 4. 이번 주 학습 (한국 시간 월요일부터, 내 모든 그룹) */}
      <section>
        <h2 className={styles.sectionTitle}>이번 주 학습</h2>
        {weekly && weekly.attemptCount === 0 && weekly.questionCount === 0 ? (
          <p className={styles.weekEmpty}>이번 주에는 아직 기록이 없어요. 문서를 열고 질문하거나 퀴즈를 풀어 보세요.</p>
        ) : (
          weekly && (
            <dl className={styles.week}>
              {/* dl/dt/dd: "이름 - 값" 짝을 나타내는 HTML 목록 */}
              <div className={styles.weekItem}>
                <dt>푼 퀴즈</dt>
                <dd>
                  {weekly.quizCount}
                  <span className={styles.weekUnit}>개</span>
                </dd>
              </div>
              <div className={styles.weekItem}>
                <dt>평균 점수</dt>
                <dd>
                  {weekly.averageScore ?? '-'}
                  {weekly.averageScore !== null && <span className={styles.weekUnit}>점</span>}
                </dd>
              </div>
              <div className={styles.weekItem}>
                <dt>틀린 문제</dt>
                <dd>
                  {weekly.wrongCount}
                  <span className={styles.weekUnit}>개</span>
                </dd>
              </div>
              <div className={styles.weekItem}>
                <dt>AI에게 한 질문</dt>
                <dd>
                  {weekly.questionCount}
                  <span className={styles.weekUnit}>개</span>
                </dd>
              </div>
            </dl>
          )
        )}
        {weekly && weekly.wrongCount > 0 && (
          <p className={styles.weekHint}>틀린 문제는 그룹 화면의 "학습 현황" 탭 오답 노트에서 다시 볼 수 있어요.</p>
        )}
      </section>
    </div>
  )
}

export default MainPage
