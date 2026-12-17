import { Link } from 'react-router'
import type { QuizResult } from '../../types/api'
import styles from './QuizPage.module.css'

type QuizResultViewProps = {
  result: QuizResult
  onRetry: () => void
}

// 제출 결과: 점수 + 문제별 정답·내 답·해설·근거 페이지
// 정답 보기는 청록(--done-*), 내가 고른 오답은 실패 색(--failed-*)
function QuizResultView({ result, onRetry }: QuizResultViewProps) {
  const perfect = result.score === result.total

  return (
    <>
      <section className={styles.scoreBlock}>
        <div>
          <p className={styles.scoreLabel}>점수</p>
          <p className={styles.score}>
            {result.score} <span className={styles.scoreTotal}>/ {result.total}</span>
          </p>
          <p className={styles.scoreMessage}>
            {perfect ? '모두 맞혔어요!' : '틀린 문제는 해설과 근거 페이지로 다시 확인해 보세요.'}
          </p>
        </div>
        <div className={styles.scoreActions}>
          <button type="button" className={styles.navButton} onClick={onRetry}>
            다시 풀기
          </button>
          <Link to={`/documents/${result.documentId}`} className={styles.submitButton}>
            문서로 돌아가기
          </Link>
        </div>
      </section>

      <ol className={styles.results}>
        {result.results.map((r) => (
          <li key={r.questionId} className={styles.resultItem}>
            <div className={styles.resultHead}>
              <span className={styles.questionNo}>Q{r.orderNo}</span>
              <span className={r.correct ? styles.badgeCorrect : styles.badgeWrong}>{r.correct ? '정답' : '오답'}</span>
              {/* 힌트를 받은 문제 표시 (점수는 그대로, 어디서 막혔는지 돌아볼 수 있게) */}
              {r.hintLevel === 1 && <span className={styles.badgeHelp}>힌트 1단계</span>}
              {r.hintLevel === 2 && <span className={styles.badgeHelp}>힌트 2단계 · 근거 페이지</span>}
            </div>
            <p className={styles.resultQuestion}>{r.question}</p>

            <ul className={styles.resultOptions}>
              {r.options.map((option, i) => {
                const isAnswer = i === r.answerIndex
                const isMyWrong = i === r.selectedIndex && !r.correct
                const className = isAnswer
                  ? `${styles.resultOption} ${styles.resultOptionAnswer}`
                  : isMyWrong
                    ? `${styles.resultOption} ${styles.resultOptionWrong}`
                    : styles.resultOption
                return (
                  <li key={i} className={className}>
                    <span className={styles.optionMark}>{i + 1}</span>
                    <span className={styles.resultOptionText}>{option}</span>
                    {isAnswer && <span className={styles.optionTag}>정답</span>}
                    {i === r.selectedIndex && <span className={styles.optionTag}>내 답</span>}
                  </li>
                )
              })}
            </ul>
            {r.selectedIndex === null && <p className={styles.noAnswer}>답하지 않은 문제예요.</p>}

            <p className={styles.explanation}>{r.explanation}</p>
            {/* ?page=12 → 문서 화면이 12쪽을 열고 깜박여 준다 */}
            <Link to={`/documents/${result.documentId}?page=${r.sourcePage}`} className={styles.sourceLink}>
              근거 {r.sourcePage}쪽 보기 →
            </Link>
          </li>
        ))}
      </ol>
    </>
  )
}

export default QuizResultView
