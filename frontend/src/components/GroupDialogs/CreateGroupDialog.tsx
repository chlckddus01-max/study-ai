import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../../api/client'
import { createGroup } from '../../api/groupApi'
import { useGroupStore } from '../../stores/groupStore'
import Modal from '../Modal/Modal'
import styles from './GroupDialogs.module.css'

// "＋ 새 그룹" 창: 이름·설명을 받아 그룹을 만들고, 만든 그룹 화면으로 이동한다
function CreateGroupDialog({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const upsertGroup = useGroupStore((s) => s.upsertGroup)

  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    if (!name.trim()) {
      setError('그룹 이름을 입력해 주세요')
      return
    }
    setError(null)
    setIsSubmitting(true)
    try {
      const group = await createGroup(name.trim(), description.trim())
      upsertGroup(group) // 왼쪽 메뉴에 바로 나타난다
      onClose()
      navigate(`/groups/${group.id}/documents`)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : '그룹을 만들지 못했어요.')
      setIsSubmitting(false)
    }
  }

  return (
    <Modal title="새 스터디 그룹" onClose={onClose}>
      <form className={styles.form} onSubmit={handleSubmit} noValidate>
        <div className={styles.field}>
          <label htmlFor="group-name" className={styles.label}>
            그룹 이름
          </label>
          <input
            id="group-name"
            className={error ? `${styles.input} ${styles.inputError}` : styles.input}
            value={name}
            onChange={(e) => setName(e.target.value)}
            maxLength={50}
            placeholder="예: 운영체제 스터디"
            autoFocus
          />
          {error && <p className={styles.error}>{error}</p>}
        </div>
        <div className={styles.field}>
          <label htmlFor="group-description" className={styles.label}>
            설명<span className={styles.optional}>선택</span>
          </label>
          <input
            id="group-description"
            className={styles.input}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            maxLength={200}
            placeholder="예: 매주 화요일 저녁, 공룡책 3~6장"
          />
        </div>
        <p className={styles.help}>만들면 초대 코드가 생겨요. 코드를 알려 주면 다른 사람도 참여할 수 있어요.</p>
        <div className={styles.actions}>
          <button type="button" className={styles.cancel} onClick={onClose}>
            취소
          </button>
          <button type="submit" className={styles.submit} disabled={isSubmitting}>
            {isSubmitting ? '만드는 중…' : '만들기'}
          </button>
        </div>
      </form>
    </Modal>
  )
}

export default CreateGroupDialog
