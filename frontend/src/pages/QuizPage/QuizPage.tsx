import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import { fetchFiftyFifty, fetchHint, fetchQuiz, submitQuiz } from '../../api/quizApi'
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

  // ── 도움(힌트, 50:50): 문제마다 한 번씩 ──
  // hints[i]: i번 문제에서 받은 글 힌트 (안 받았으면 null)
  // removed[i]: i번 문제에서 50:50으로 지운 보기 번호 2개 (안 썼으면 null)
  const [hints, setHints] = useState<(string | null)[]>([])
  const [removed, setRemoved] = useState<(number[] | null)[]>([])
  // 지금 서버에 요청 중인 도움 (버튼을 두 번 누르지 못하게)
  const [helpLoading, setHelpLoading] = useState<'hint' | 'fifty' | null>(null)
  const [helpError, setHelpError] = useState<string | null>(null)

  useEffect(() => {
    let ignore = false
    fetchQuiz(id)
      .then((q) => {
        if (ignore) return
        setQuiz(q)
        setSelected(q.questions.map(() => null)) // 문제 수만큼 null로 채운 배열
        // 이번 풀이에서 이미 받은 도움은 서버가 다시 알려 준다 (새로고침해도 받은 힌트가 그대로 보이게)
        setHints(q.questions.map((question) => question.hint))
        setRemoved(q.questions.map((question) => question.removedOptions))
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
  const currentHint = hints[current] ?? null
  const currentRemoved = removed[current] ?? null

  function choose(optionIndex: number) {
    // 배열의 한 칸만 바꾼 "새 배열"을 만든다 (state는 직접 고치지 않는다)
    setSelected((prev) => prev.map((s, i) => (i === current ? optionIndex : s)))
    setIsConfirming(false)
  }

  // 배열의 current 칸만 바꾼 새 배열 (hints, removed에 같이 쓰는 작은 도우미)
  function replaceAt<T>(list: T[], index: number, value: T): T[] {
    return list.map((item, i) => (i === index ? value : item))
  }

  // "힌트 보기": 서버에서 받아 와야 한다 (퀴즈를 불러올 때 함께 오지 않는다)
  async function showHint() {
    if (!quiz) return
    const index = current // 응답이 오기 전에 다른 문제로 넘어가도, 요청한 문제 칸에 넣는다
    setHelpLoading('hint')
    setHelpError(null)
    try {
      const res = await fetchHint(quiz.id, quiz.questions[index].id)
      setHints((prev) => replaceAt(prev, index, res.hint))
    } catch (e) {
      setHelpError(e instanceof ApiError ? e.message : '힌트를 불러오지 못했어요.')
    } finally {
      setHelpLoading(null)
    }
  }

  // "50:50": 서버가 알려 준 오답 2개를 흐리게 하고 누를 수 없게 한다
  async function applyFiftyFifty() {
    if (!quiz) return
    const index = current
    setHelpLoading('fifty')
    setHelpError(null)
    try {
      const res = await fetchFiftyFifty(quiz.id, quiz.questions[index].id)
      setRemoved((prev) => replaceAt(prev, index, res.removedOptions))
      // 지워진 보기를 이미 골라 두었다면 선택을 푼다
      setSelected((prev) => replaceAt(prev, index, res.removedOptions.includes(prev[index] ?? -1) ? null : prev[index]))
    } catch (e) {
      setHelpError(e instanceof ApiError ? e.message : '50:50을 쓰지 못했어요.')
    } finally {
      setHelpLoading(null)
    }
  }

  // 다른 문제로 이동 (도움 오류 문구는 그 문제에만 해당하므로 지운다)
  function goTo(index: number) {
    setCurrent(index)
    setHelpError(null)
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

  // "다시 풀기": 답과 결과, 받은 도움을 비우고 1번 문제부터.
  // 서버도 제출할 때 이전 도움 기록을 그 제출에 묶었으므로, 새 풀이에서는 힌트·50:50을 다시 쓸 수 있다
  function retry() {
    setSelected(quiz ? quiz.questions.map(() => null) : [])
    setHints(quiz ? quiz.questions.map(() => null) : [])
    setRemoved(quiz ? quiz.questions.map(() => null) : [])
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

            {/* 도움 버튼: 문제마다 각각 한 번. 글 힌트가 없는 예전 퀴즈는 "힌트 보기"를 숨기고 50:50만 */}
            <div className={styles.helpBar}>
              {question.hasHint && (
                <button
                  type="button"
                  className={styles.helpButton}
                  onClick={showHint}
                  disabled={currentHint !== null || helpLoading !== null}
                >
                  {helpLoading === 'hint' ? '불러오는 중…' : currentHint !== null ? '힌트를 봤어요' : '힌트 보기'}
                </button>
              )}
              <button
                type="button"
                className={styles.helpButton}
                onClick={applyFiftyFifty}
                disabled={currentRemoved !== null || helpLoading !== null}
              >
                {helpLoading === 'fifty' ? '지우는 중…' : '50:50'}
              </button>
            </div>
            {currentHint && (
              <p className={styles.hintBox}>
                <span className={styles.hintLabel}>힌트</span>
                {currentHint}
              </p>
            )}
            {helpError && <p className={styles.error}>{helpError}</p>}

            <ul className={styles.options}>
              {question.options.map((option, i) => {
                // 50:50으로 지운 보기: 흐리게, 줄을 긋고, 누를 수 없게
                const isRemoved = currentRemoved?.includes(i) ?? false
                const className = [
                  styles.option,
                  selected[current] === i ? styles.optionSelected : '',
                  isRemoved ? styles.optionRemoved : '',
                ].join(' ')
                return (
                  <li key={i}>
                    <button
                      type="button"
                      className={className}
                      onClick={() => choose(i)}
                      disabled={isRemoved}
                      aria-label={isRemoved ? `${i + 1}번 보기 (50:50으로 지워짐)` : undefined}
                    >
                      <span className={styles.optionMark}>{i + 1}</span>
                      <span className={styles.optionText}>{option}</span>
                    </button>
                  </li>
                )
              })}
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
                onClick={() => goTo(current - 1)}
                disabled={current === 0}
              >
                ← 이전
              </button>
              {isLast ? (
                <button type="button" className={styles.submitButton} onClick={submit} disabled={isSubmitting}>
                  {isSubmitting ? '채점하는 중…' : isConfirming ? '그대로 제출' : '제출하기'}
                </button>
              ) : (
                <button type="button" className={styles.navButton} onClick={() => goTo(current + 1)}>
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
                  onClick={() => goTo(i)}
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
