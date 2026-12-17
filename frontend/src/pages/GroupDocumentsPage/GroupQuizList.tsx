import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { fetchGroupQuizzes } from '../../api/quizApi'
import type { QuizSummary } from '../../types/api'
import { formatMonthDot } from '../../utils/date'
import { SkeletonRows, WakeNotice } from '../../components/Loading/Loading'
import styles from './GroupQuizList.module.css'

// 그룹 화면 "퀴즈" 탭: 이 그룹 문서들로 만든 퀴즈 목록 (최신순). 줄을 누르면 퀴즈를 푼다.
// 탭을 눌러 이 컴포넌트가 처음 그려질 때 목록을 불러온다 (문서 탭만 볼 때는 요청하지 않는다)
function GroupQuizList({ groupId }: { groupId: number }) {
  const [quizzes, setQuizzes] = useState<QuizSummary[]>([])
  const [isLoaded, setIsLoaded] = useState(false)

  useEffect(() => {
    let ignore = false
    fetchGroupQuizzes(groupId)
      .then((list) => {
        if (!ignore) setQuizzes(list)
      })
      .catch(() => {})
      .finally(() => {
        if (!ignore) setIsLoaded(true)
      })
    return () => {
      ignore = true
    }
  }, [groupId])

  return (
    <section>
      <h2 className={styles.title}>{isLoaded ? `퀴즈 ${quizzes.length}개` : '퀴즈'}</h2>
      <WakeNotice waiting={!isLoaded} />
      <div className={`${styles.row} ${styles.headerRow}`}>
        <span>문서</span>
        <span>만든 사람</span>
        <span>날짜</span>
        <span className={styles.right}>내 최고 점수</span>
      </div>
      {!isLoaded && <SkeletonRows rows={3} />}
      <ul className={styles.list}>
        {quizzes.map((q) => (
          <li key={q.id}>
            <Link to={`/quizzes/${q.id}`} className={styles.row}>
              <span className={styles.main}>
                {q.documentName}
                <span className={styles.count}>{q.questionCount}문제</span>
              </span>
              <span className={styles.sub}>{q.createdByNickname ?? '-'}</span>
              <span className={styles.sub}>{formatMonthDot(q.createdAt)}</span>
              <span className={styles.right}>
                {q.myBestScore === null ? (
                  <span className={styles.notYet}>풀어 보기 →</span>
                ) : (
                  <span className={styles.score}>
                    {q.myBestScore} / {q.questionCount}
                  </span>
                )}
              </span>
            </Link>
          </li>
        ))}
      </ul>
      {isLoaded && quizzes.length === 0 && (
        <p className={styles.empty}>아직 만든 퀴즈가 없어요. 문서를 열고 "퀴즈 만들기"를 눌러 보세요.</p>
      )}
    </section>
  )
}

export default GroupQuizList
