import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError } from '../../api/client'
import { createQuiz, fetchDocumentQuizzes } from '../../api/quizApi'
import Modal from '../../components/Modal/Modal'
import type { QuizSummary } from '../../types/api'
import { formatMonthDot } from '../../utils/date'
import styles from './CreateQuizDialog.module.css'

const COUNTS = [5, 10] // 고를 수 있는 문제 수

// "퀴즈 만들기" 창: 문제 수를 골라 새 퀴즈를 만들거나, 이 문서로 이미 만든 퀴즈를 다시 푼다.
// (이미 있는 퀴즈를 먼저 보여 주는 이유: AI 호출은 무료 사용량이 제한돼 있어서, 같은 문서로 계속 새로 만들기보다 다시 풀기를 권한다)
function CreateQuizDialog({ documentId, onClose }: { documentId: number; onClose: () => void }) {
  const navigate = useNavigate()
  const [count, setCount] = useState(5)
  const [existing, setExisting] = useState<QuizSummary[]>([])
  const [isCreating, setIsCreating] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let ignore = false
    fetchDocumentQuizzes(documentId)
      .then((quizzes) => {
        if (!ignore) setExisting(quizzes)
      })
      .catch(() => {}) // 목록을 못 불러와도 새로 만들기는 할 수 있다
    return () => {
      ignore = true
    }
  }, [documentId])

  async function handleCreate() {
    setIsCreating(true)
    setError(null)
    try {
      const quiz = await createQuiz(documentId, count)
      navigate(`/quizzes/${quiz.id}`) // 만들어지면 바로 푸는 화면으로
    } catch (e) {
      setError(e instanceof ApiError ? e.message : '퀴즈를 만들지 못했어요. 잠시 후 다시 시도해 주세요.')
      setIsCreating(false)
    }
  }

  // 만드는 중에는 창을 닫지 않는다 (Esc·바깥 클릭도 무시). 닫아도 서버는 계속 만들기 때문에 헷갈리지 않게
  function handleClose() {
    if (!isCreating) onClose()
  }

  return (
    <Modal title="퀴즈 만들기" onClose={handleClose}>
      <div className={styles.body}>
        <div>
          <p className={styles.label}>문제 수</p>
          {/* 두 버튼 중 하나만 눌린 상태(선택)가 된다 */}
          <div className={styles.counts}>
            {COUNTS.map((n) => (
              <button
                key={n}
                type="button"
                className={n === count ? `${styles.count} ${styles.countActive}` : styles.count}
                onClick={() => setCount(n)}
                disabled={isCreating}
              >
                {n}문제
              </button>
            ))}
          </div>
        </div>

        {isCreating ? (
          <p className={styles.creating}>
            <span className={styles.spinner} />
            AI가 문서를 읽고 문제를 만드는 중이에요. 10~30초쯤 걸려요.
          </p>
        ) : (
          <p className={styles.help}>문서 내용만으로 4지선다 문제를 만들고, 문제마다 해설과 근거 페이지를 붙여요.</p>
        )}
        {error && <p className={styles.error}>{error}</p>}

        {existing.length > 0 && (
          <div>
            <p className={styles.label}>이 문서로 만든 퀴즈</p>
            <ul className={styles.list}>
              {existing.map((q) => (
                <li key={q.id}>
                  <Link to={`/quizzes/${q.id}`} className={styles.row}>
                    <span>
                      {q.questionCount}문제 · {formatMonthDot(q.createdAt)}
                      {q.createdByNickname && ` · ${q.createdByNickname}`}
                    </span>
                    <span className={styles.best}>
                      {q.myBestScore === null ? '아직 안 풂' : `최고 ${q.myBestScore} / ${q.questionCount}`}
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        )}

        <div className={styles.actions}>
          <button type="button" className={styles.cancel} onClick={handleClose} disabled={isCreating}>
            취소
          </button>
          <button type="button" className={styles.submit} onClick={handleCreate} disabled={isCreating}>
            {isCreating ? '만드는 중…' : '새로 만들기'}
          </button>
        </div>
      </div>
    </Modal>
  )
}

export default CreateQuizDialog
