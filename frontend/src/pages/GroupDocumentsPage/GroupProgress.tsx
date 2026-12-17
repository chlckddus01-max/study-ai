import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { fetchGroupStats, fetchWrongAnswers } from '../../api/statsApi'
import type { Activity, GroupStats, WrongAnswer } from '../../types/api'
import { formatMonthDot } from '../../utils/date'
import { SkeletonRows, WakeNotice } from '../../components/Loading/Loading'
import styles from './GroupProgress.module.css'

// 그룹 화면 "학습 현황" 탭: 위는 멤버별 표, 아래는 내 오답 노트.
// 탭을 눌러 처음 그려질 때 두 요청을 함께 보낸다.
function GroupProgress({ groupId }: { groupId: number }) {
  const [stats, setStats] = useState<GroupStats | null>(null)
  const [wrongAnswers, setWrongAnswers] = useState<WrongAnswer[]>([])
  const [isLoaded, setIsLoaded] = useState(false)
  // 표에 보여 줄 기간: 전체 / 최근 7일
  const [period, setPeriod] = useState<'total' | 'recent'>('total')

  useEffect(() => {
    let ignore = false
    Promise.all([fetchGroupStats(groupId), fetchWrongAnswers(groupId)])
      .then(([s, w]) => {
        if (ignore) return
        setStats(s)
        setWrongAnswers(w)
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
    <>
      <section>
        <div className={styles.titleRow}>
          <h2 className={styles.title}>멤버별 학습 현황</h2>
          <div className={styles.periods}>
            <button
              type="button"
              className={period === 'total' ? `${styles.period} ${styles.periodActive}` : styles.period}
              onClick={() => setPeriod('total')}
            >
              전체
            </button>
            <button
              type="button"
              className={period === 'recent' ? `${styles.period} ${styles.periodActive}` : styles.period}
              onClick={() => setPeriod('recent')}
            >
              최근 7일
            </button>
          </div>
        </div>

        {/* tableScroll: 폰에서 표가 화면보다 넓어지면 이 상자 안에서만 옆으로 스크롤 */}
        <WakeNotice waiting={!isLoaded} />
        <div className={styles.tableScroll}>
          <div className={`${styles.row} ${styles.headerRow}`}>
            <span>멤버</span>
            <span className={styles.num}>푼 퀴즈</span>
            <span className={styles.num}>평균 점수</span>
            <span className={styles.num}>힌트 사용률</span>
            <span className={styles.num}>질문</span>
            <span className={styles.num}>마지막 활동</span>
          </div>
          {!isLoaded && <SkeletonRows rows={3} />}
          <ul className={styles.list}>
            {stats?.members.map((m) => {
              // period 값으로 전체/최근 7일 중 하나를 고른다 (m['total'] 또는 m['recent'])
              const a: Activity = m[period]
              return (
                <li key={m.userId} className={m.me ? `${styles.row} ${styles.me}` : styles.row}>
                  <span className={styles.name}>
                    {m.nickname}
                    {m.me && <span className={styles.meTag}>나</span>}
                    {m.role === 'OWNER' && <span className={styles.ownerTag}>만든 사람</span>}
                  </span>
                  <span className={styles.num}>
                    {a.quizCount}개{a.attemptCount > a.quizCount && <span className={styles.dim}> ({a.attemptCount}회)</span>}
                  </span>
                  <span className={styles.num}>{a.averageScore === null ? '-' : `${a.averageScore}점`}</span>
                  {/* 푼 문제 중 힌트를 한 단계라도 받은 비율 */}
                  <span className={styles.num}>{a.hintRate === null ? '-' : `${a.hintRate}%`}</span>
                  <span className={styles.num}>{a.questionCount}개</span>
                  <span className={`${styles.num} ${styles.dim}`}>
                    {m.lastActivityAt ? formatMonthDot(m.lastActivityAt) : '-'}
                  </span>
                </li>
              )
            })}
          </ul>
        </div>
        <p className={styles.note}>
          이 그룹 문서로 푼 퀴즈와 AI에게 한 질문만 세요. 평균 점수는 제출할 때마다의 정답률 평균, 힌트 사용률은 푼
          문제 중 힌트를 한 단계라도 받은 문제의 비율이에요.
        </p>
      </section>

      <section>
        <h2 className={styles.title}>내 오답 노트 {wrongAnswers.length > 0 && <span className={styles.dim}>{wrongAnswers.length}개</span>}</h2>
        {isLoaded && wrongAnswers.length === 0 && (
          <p className={styles.empty}>아직 틀린 문제가 없어요. 퀴즈를 풀면 틀린 문제가 여기에 모여요.</p>
        )}
        <ul className={styles.wrongList}>
          {wrongAnswers.map((w) => (
            <li key={w.questionId} className={styles.wrongItem}>
              <p className={styles.wrongMeta}>
                {w.documentName} · {formatMonthDot(w.answeredAt)}
              </p>
              <p className={styles.wrongQuestion}>{w.question}</p>
              <p className={styles.answers}>
                <span className={styles.myAnswer}>
                  내 답 {w.selectedIndex === null ? '(답하지 않음)' : `${w.selectedIndex + 1}. ${w.options[w.selectedIndex]}`}
                </span>
                <span className={styles.rightAnswer}>
                  정답 {w.answerIndex + 1}. {w.options[w.answerIndex]}
                </span>
              </p>
              <p className={styles.explanation}>{w.explanation}</p>
              <div className={styles.links}>
                <Link to={`/documents/${w.documentId}?page=${w.sourcePage}`} className={styles.sourceLink}>
                  근거 {w.sourcePage}쪽 보기 →
                </Link>
                <Link to={`/quizzes/${w.quizId}`} className={styles.retryLink}>
                  이 퀴즈 다시 풀기
                </Link>
              </div>
            </li>
          ))}
        </ul>
      </section>
    </>
  )
}

export default GroupProgress
