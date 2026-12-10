import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import { fetchQuiz, submitQuiz } from '../../api/quizApi'
import type { QuizResult, QuizView } from '../../types/api'
import QuizResultView from './QuizResultView'
import styles from './QuizPage.module.css'

// 퀴즈 화면 (/quizzes/:quizId): 한 문제씩 풀고 → 마지막에 제출 → 같은 화면에서 결과를 보여 준다.
// 정답은 제출하기 전까지 브라우저에 없다 (서버가 보내지 않음). 채점도 서버가 한다.
function QuizPage() {
  const { quizId } = useParams()
  const id = Number(quizId)

  const [quiz, setQuiz] = useState<QuizView | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)

  // 지금 보고 있는 문제 위치 (0부터)
  const [current, setCurrent] = useState(0)
  // 문제마다 고른 보기 번호. 아직 안 골랐으면 null. 예: [2, null, 0, ...]
  const [selected, setSelected] = useState<(number | null)[]>([])
  // 답하지 않은 문제가 있는데 제출을 눌렀을 때 한 번 더 확인하는 중인지
  const [isConfirming, setIsConfirming] = useState(false)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState<string | null>(null)
  // 제출 결과. 있으면 푸는 화면 대신 결과 화면을 그린다
  const [result, setResult] = useState<QuizResult | null>(null)

  useEffect(() => {
    let ignore = false
    fetchQuiz(id)
      .then((q) => {
        if (ignore) return
        setQuiz(q)
        setSelected(q.questions.map(() => null)) // 문제 수만큼 null로 채운 배열
      })
      .catch((e) => {
        if (ignore) return
        const forbidden = e instanceof ApiError && e.status === 403
        setLoadError(forbidden ? '접근 권한이 없어요.' : '퀴즈를 찾을 수 없어요.')
      })
    return () => {
      ignore = true
    }
  }, [id])

  if (loadError) {
    return (
      <div className={styles.center}>
        <p>{loadError}</p>
        <Link to="/" className={styles.link}>
          ← 메인으로
        </Link>
      </div>
    )
  }
  if (!quiz) return null // 불러오는 중

  const total = quiz.questions.length
  const question = quiz.questions[current]
  const isLast = current === total - 1
  const unanswered = selected.filter((s) => s === null).length

  function choose(optionIndex: number) {
    // 배열의 한 칸만 바꾼 "새 배열"을 만든다 (state는 직접 고치지 않는다)
    setSelected((prev) => prev.map((s, i) => (i === current ? optionIndex : s)))
    setIsConfirming(false)
  }

  async function submit() {
    if (!quiz) return
    if (unanswered > 0 && !isConfirming) {
      setIsConfirming(true) // 한 번 더 누르면 그대로 제출
      return
    }
    setIsSubmitting(true)
    setSubmitError(null)
    try {
      const answers = quiz.questions.map((q, i) => ({ questionId: q.id, selectedIndex: selected[i] }))
      setResult(await submitQuiz(quiz.id, answers))
      window.scrollTo(0, 0)
    } catch (e) {
      setSubmitError(e instanceof ApiError ? e.message : '제출하지 못했어요. 다시 시도해 주세요.')
    } finally {
      setIsSubmitting(false)
      setIsConfirming(false)
    }
  }

  // "다시 풀기": 답과 결과를 비우고 1번 문제부터
  function retry() {
    setSelected(quiz ? quiz.questions.map(() => null) : [])
    setCurrent(0)
    setResult(null)
  }

  return (
    <div className={styles.page}>
      <header className={styles.topBar}>
        <Link to={`/documents/${quiz.documentId}`} className={styles.back}>
          ← {quiz.documentName}
        </Link>
        <h1 className={styles.title}>퀴즈 · {total}문제</h1>
      </header>

      <main className={styles.main}>
        {result ? (
          <QuizResultView result={result} onRetry={retry} />
        ) : (
          <>
            {/* 진행 표시: 3 / 5 와 막대 */}
            <div className={styles.progress}>
              <span className={styles.progressText}>
                {current + 1} / {total}
              </span>
              <div className={styles.progressBar}>
                <div className={styles.progressFill} style={{ width: `${((current + 1) / total) * 100}%` }} />
              </div>
            </div>

            <p className={styles.questionNo}>Q{question.orderNo}</p>
            <h2 className={styles.question}>{question.question}</h2>

            <ul className={styles.options}>
              {question.options.map((option, i) => (
                <li key={i}>
                  <button
                    type="button"
                    className={selected[current] === i ? `${styles.option} ${styles.optionSelected}` : styles.option}
                    onClick={() => choose(i)}
                  >
                    <span className={styles.optionMark}>{i + 1}</span>
                    {option}
                  </button>
                </li>
              ))}
            </ul>

            {isConfirming && (
              <p className={styles.confirm}>
                답하지 않은 문제가 {unanswered}개 있어요. 그대로 제출하면 오답으로 처리돼요.
              </p>
            )}
            {submitError && <p className={styles.error}>{submitError}</p>}

            <div className={styles.nav}>
              <button
                type="button"
                className={styles.navButton}
                onClick={() => setCurrent((c) => c - 1)}
                disabled={current === 0}
              >
                ← 이전
              </button>
              {isLast ? (
                <button type="button" className={styles.submitButton} onClick={submit} disabled={isSubmitting}>
                  {isSubmitting ? '채점하는 중…' : isConfirming ? '그대로 제출' : '제출하기'}
                </button>
              ) : (
                <button type="button" className={styles.navButton} onClick={() => setCurrent((c) => c + 1)}>
                  다음 →
                </button>
              )}
            </div>

            {/* 문제 번호 점: 답한 문제는 채워진 점. 눌러서 그 문제로 이동 */}
            <div className={styles.dots}>
              {quiz.questions.map((q, i) => (
                <button
                  key={q.id}
                  type="button"
                  aria-label={`${i + 1}번 문제로`}
                  className={[
                    styles.dot,
                    selected[i] !== null ? styles.dotAnswered : '',
                    i === current ? styles.dotCurrent : '',
                  ].join(' ')}
                  onClick={() => setCurrent(i)}
                />
              ))}
            </div>
          </>
        )}
      </main>
    </div>
  )
}

export default QuizPage
