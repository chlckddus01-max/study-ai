import { useEffect, useState } from 'react'
import type { MouseEvent } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import { apiUrl } from '../../api/config'
import { fetchHint, fetchQuiz, fetchSourceHint, submitQuiz } from '../../api/quizApi'
import type { QuizResult, QuizView } from '../../types/api'
import { Skeleton, WakeNotice } from '../../components/Loading/Loading'
import { useLoadedPdf } from '../../pdf/useLoadedPdf'
import PdfSheet from './PdfSheet'
import SourcePagePanel from './SourcePagePanel'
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

  // ── 힌트 두 단계: 1단계 글 힌트 → 2단계 근거 페이지 ──
  // hints[i]: i번 문제에서 받은 글 힌트 (안 받았으면 null)
  // hintPages[i]: i번 문제에서 받은 근거 페이지 번호 (안 받았으면 null)
  const [hints, setHints] = useState<(string | null)[]>([])
  const [hintPages, setHintPages] = useState<(number | null)[]>([])
  const [isHintLoading, setIsHintLoading] = useState(false) // 요청 중에는 버튼을 막는다 (두 번 누르기 방지)
  const [hintError, setHintError] = useState<string | null>(null)
  // 근거 페이지 창에 보여 줄 페이지 번호. null이면 닫힘
  const [openPage, setOpenPage] = useState<number | null>(null)
  // 화면 폭 768px 이상이면 퀴즈 오른쪽 칸에, 폰(768px 미만)은 아래에서 올라오는 창에 연다
  const isWide = useIsWide()
  // 근거 PDF: 힌트를 처음 누를 때 한 번만 받고, 이 퀴즈 화면에 있는 동안 계속 다시 쓴다 (창을 닫았다 열어도 다시 안 받음).
  // 훅은 return보다 앞에서 항상 불러야 해서, 퀴즈가 오기 전에는 빈 주소로 부르고 load()도 하지 않는다
  const sourcePdf = useLoadedPdf(quiz ? apiUrl(`/api/documents/${quiz.documentId}/file`) : '')

  useEffect(() => {
    let ignore = false
    fetchQuiz(id)
      .then((q) => {
        if (ignore) return
        setQuiz(q)
        setSelected(q.questions.map(() => null)) // 문제 수만큼 null로 채운 배열
        // 이번 풀이에서 이미 받은 힌트는 서버가 다시 알려 준다 (새로고침해도 받은 힌트가 그대로 보이게)
        setHints(q.questions.map((question) => question.hint))
        setHintPages(q.questions.map((question) => question.hintPage))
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
  // 불러오는 중: 상단 바·문제·보기 자리를 회색 막대로 미리 보여 주고, 5초 넘으면 "서버를 깨우는 중" 안내
  if (!quiz) {
    return (
      <div className={styles.page}>
        <header className={styles.topBar}>
          <Skeleton width={160} height={16} />
        </header>
        <main className={styles.main} role="status" aria-label="퀴즈를 불러오는 중">
          <WakeNotice waiting className={styles.wakeNotice} />
          <div className={styles.skeletonQuestion}>
            <Skeleton width={36} height={14} />
            <Skeleton width="75%" height={22} />
          </div>
          <div className={styles.skeletonOptions}>
            {[0, 1, 2, 3].map((i) => (
              <Skeleton key={i} height={52} />
            ))}
          </div>
        </main>
      </div>
    )
  }

  const total = quiz.questions.length
  const question = quiz.questions[current]
  const isLast = current === total - 1
  const unanswered = selected.filter((s) => s === null).length
  const currentHint = hints[current] ?? null
  const currentHintPage = hintPages[current] ?? null
  // 다음에 받을 단계: 글 힌트가 있고 아직 안 받았으면 1단계, 아니면 2단계(근거 페이지). 둘 다 받았으면 없음
  const nextHintStep: 1 | 2 | null = currentHintPage !== null ? null : question.hasHint && currentHint === null ? 1 : 2

  function choose(optionIndex: number) {
    // 배열의 한 칸만 바꾼 "새 배열"을 만든다 (state는 직접 고치지 않는다)
    setSelected((prev) => prev.map((s, i) => (i === current ? optionIndex : s)))
    setIsConfirming(false)
  }

  // 배열의 index 칸만 바꾼 새 배열 (hints, hintPages에 같이 쓰는 작은 도우미)
  function replaceAt<T>(list: T[], index: number, value: T): T[] {
    return list.map((item, i) => (i === index ? value : item))
  }

  // "힌트 보기": 누를 때마다 한 단계씩. 서버에서 받아 온다 (퀴즈를 불러올 때 함께 오지 않는다)
  async function showNextHint() {
    if (!quiz || nextHintStep === null) return
    const index = current // 응답이 오기 전에 다른 문제로 넘어가도, 요청한 문제 칸에 넣는다
    const questionId = quiz.questions[index].id
    // 힌트를 처음 누를 때 PDF를 미리 받기 시작한다 → 2단계(근거 페이지)를 누를 때쯤이면 이미 준비돼 있다.
    // 두 번째부터는 아무 일도 하지 않는다 (한 번만 받음)
    sourcePdf.load()
    setIsHintLoading(true)
    setHintError(null)
    try {
      if (nextHintStep === 1) {
        const res = await fetchHint(quiz.id, questionId)
        setHints((prev) => replaceAt(prev, index, res.hint))
      } else {
        const res = await fetchSourceHint(quiz.id, questionId)
        setHintPages((prev) => replaceAt(prev, index, res.sourcePage))
        setOpenPage(res.sourcePage) // 2단계: 근거 페이지를 바로 연다
      }
    } catch (e) {
      setHintError(e instanceof ApiError ? e.message : '힌트를 불러오지 못했어요.')
    } finally {
      setIsHintLoading(false)
    }
  }

  // "PDF ○쪽 다시 보기" 링크를 눌렀을 때: 새 탭으로 가지 않고 같은 화면에서 연다 (퀴즈와 PDF를 오가지 않게).
  // 768px 이상은 오른쪽 칸, 폰은 아래에서 올라오는 창 (어느 쪽인지는 isWide가 정한다).
  // Ctrl/⌘/Shift를 누르고 클릭하면 브라우저 기본 동작대로 새 탭·새 창에 열리게 둔다 (링크 주소는 그대로 있다)
  function openSourcePage(e: MouseEvent<HTMLAnchorElement>, page: number) {
    if (e.ctrlKey || e.metaKey || e.shiftKey) return
    e.preventDefault()
    sourcePdf.load() // 새로고침 뒤 받은 힌트로 바로 여는 경우 (이미 받았으면 아무 일 없음)
    setOpenPage(page)
  }

  const closePdf = () => setOpenPage(null)

  // 다른 문제로 이동 (힌트 오류 문구는 그 문제에만 해당하므로 지운다)
  function goTo(index: number) {
    setCurrent(index)
    setHintError(null)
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

  // "다시 풀기": 답과 결과, 받은 힌트를 비우고 1번 문제부터.
  // 서버도 제출할 때 이전 힌트 기록을 그 제출에 묶었으므로, 새 풀이에서는 힌트를 처음부터 다시 받는다
  function retry() {
    setSelected(quiz ? quiz.questions.map(() => null) : [])
    setHints(quiz ? quiz.questions.map(() => null) : [])
    setHintPages(quiz ? quiz.questions.map(() => null) : [])
    setCurrent(0)
    setResult(null)
  }

  // 근거 페이지 한 장 (오른쪽 칸과 아래 창이 같은 것을 쓴다)
  const sourcePanel = openPage !== null && (
    <SourcePagePanel
      documentName={quiz.documentName}
      page={openPage}
      pdf={sourcePdf.doc}
      status={sourcePdf.status}
      onRetry={sourcePdf.load}
      onClose={closePdf}
    />
  )
  const isSplit = openPage !== null && isWide // 왼쪽 퀴즈 + 오른쪽 근거 페이지 두 칸

  return (
    <div className={isSplit ? `${styles.page} ${styles.pageSplit}` : styles.page}>
      <header className={styles.topBar}>
        <Link to={`/documents/${quiz.documentId}`} className={styles.back}>
          ← {quiz.documentName}
        </Link>
        <h1 className={styles.title}>퀴즈 · {total}문제</h1>
      </header>

      <div className={isSplit ? styles.split : undefined}>
        <div className={isSplit ? styles.quizPane : undefined}>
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

                {/* 힌트: 정답을 알려 주지 않고 학습을 돕는 두 단계.
                1단계 글 힌트(생각할 방향) → 2단계 근거 페이지(다시 읽을 곳). 글 힌트가 없는 예전 퀴즈는 바로 2단계 */}
                {currentHint && (
                  <p className={styles.hintBox}>
                    <span className={styles.hintLabel}>힌트</span>
                    {currentHint}
                  </p>
                )}
                {currentHintPage !== null && (
                  <p className={`${styles.hintBox} ${styles.hintBoxSource}`}>
                    <span className={styles.hintLabel}>근거</span>
                    <a
                      href={`/documents/${quiz.documentId}?page=${currentHintPage}`}
                      target="_blank" // 평소에는 openSourcePage가 막고 같은 화면에 연다. Ctrl/⌘ 클릭일 때만 새 탭
                      rel="noopener noreferrer" // 새 탭이 이 탭(window.opener)을 건드리지 못하게
                      className={styles.hintLink}
                      onClick={(e) => openSourcePage(e, currentHintPage)}
                    >
                      PDF {currentHintPage}쪽 다시 보기
                    </a>
                  </p>
                )}
                {nextHintStep !== null && (
                  <div className={styles.helpBar}>
                    <button type="button" className={styles.helpButton} onClick={showNextHint} disabled={isHintLoading}>
                      {isHintLoading
                        ? '불러오는 중…'
                        : nextHintStep === 1 || currentHint === null
                          ? '힌트 보기'
                          : '힌트 더 보기'}
                    </button>
                    {/* 다음에 무엇이 나오는지 미리 알려 준다 */}
                    <span className={styles.helpNote}>
                      {nextHintStep === 1 ? '생각할 방향을 알려 줘요' : '근거가 있는 PDF 페이지를 알려 줘요'}
                    </span>
                  </div>
                )}
                {hintError && <p className={styles.error}>{hintError}</p>}

                <ul className={styles.options}>
                  {question.options.map((option, i) => (
                    <li key={i}>
                      <button
                        type="button"
                        className={
                          selected[current] === i ? `${styles.option} ${styles.optionSelected}` : styles.option
                        }
                        onClick={() => choose(i)}
                      >
                        <span className={styles.optionMark}>{i + 1}</span>
                        <span className={styles.optionText}>{option}</span>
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
        {/* 오른쪽 칸: 근거 페이지. 퀴즈(왼쪽)는 그대로 남아 있어서 고른 답·진행 상태가 바뀌지 않는다 */}
        {isSplit && <aside className={styles.pdfPane}>{sourcePanel}</aside>}
      </div>

      {openPage !== null && !isWide && (
        <PdfSheet label={`${quiz.documentName} 근거 ${openPage}쪽`} onClose={closePdf}>
          {sourcePanel}
        </PdfSheet>
      )}
    </div>
  )
}

// 화면 폭이 768px 이상(폰이 아님)인지. 창 크기가 바뀌면(브라우저 창 조절, 태블릿 회전) 다시 계산한다.
// matchMedia: CSS 미디어쿼리와 같은 조건을 JS에서 검사한다 (tokens.css의 폰 기준 767.98px와 같은 숫자)
const WIDE_QUERY = '(min-width: 768px)'

function useIsWide() {
  const [isWide, setIsWide] = useState(() => window.matchMedia(WIDE_QUERY).matches)
  useEffect(() => {
    const media = window.matchMedia(WIDE_QUERY)
    const update = () => setIsWide(media.matches)
    media.addEventListener('change', update) // 조건이 바뀔 때만 불린다
    return () => media.removeEventListener('change', update)
  }, [])
  return isWide
}

export default QuizPage
