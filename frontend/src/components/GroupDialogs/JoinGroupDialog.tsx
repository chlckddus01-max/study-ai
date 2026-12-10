import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../../api/client'
import { joinGroup } from '../../api/groupApi'
import { useGroupStore } from '../../stores/groupStore'
import Modal from '../Modal/Modal'
import styles from './GroupDialogs.module.css'

// "초대 코드로 참여" 창: 코드 8자리를 받아 그룹에 들어가고, 그 그룹 화면으로 이동한다
function JoinGroupDialog({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const upsertGroup = useGroupStore((s) => s.upsertGroup)

  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const trimmed = code.trim()
    if (!trimmed) {
      setError('초대 코드를 입력해 주세요')
      return
    }
    setError(null)
    setIsSubmitting(true)
    try {
      const group = await joinGroup(trimmed)
      upsertGroup(group)
      onClose()
      navigate(`/groups/${group.id}/documents`)
    } catch (err) {
      // 404면 서버 문구("초대 코드를 찾을 수 없어요…")를 그대로 보여 준다
      setError(err instanceof ApiError ? err.message : '그룹에 참여하지 못했어요.')
      setIsSubmitting(false)
    }
  }

  return (
    <Modal title="초대 코드로 참여" onClose={onClose}>
      <form className={styles.form} onSubmit={handleSubmit} noValidate>
        <div className={styles.field}>
          <label htmlFor="invite-code" className={styles.label}>
            초대 코드
          </label>
          <input
            id="invite-code"
            className={`${styles.input} ${styles.code} ${error ? styles.inputError : ''}`}
            value={code}
            // 영문·숫자만 남기고 대문자로 (코드는 대문자+숫자 8자리)
            onChange={(e) => setCode(e.target.value.replace(/[^a-zA-Z0-9]/g, '').toUpperCase())}
            maxLength={8}
            placeholder="ABCD2345"
            autoComplete="off"
            autoFocus
          />
          {error ? (
            <p className={styles.error}>{error}</p>
          ) : (
            <p className={styles.help}>그룹을 만든 사람에게 받은 8자리 코드를 입력해 주세요.</p>
          )}
        </div>
        <div className={styles.actions}>
          <button type="button" className={styles.cancel} onClick={onClose}>
            취소
          </button>
          <button type="submit" className={styles.submit} disabled={isSubmitting}>
            {isSubmitting ? '참여하는 중…' : '참여하기'}
          </button>
        </div>
      </form>
    </Modal>
  )
}

export default JoinGroupDialog
