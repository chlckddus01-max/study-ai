import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../../api/client'
import { deleteGroup, leaveGroup, reissueInviteCode, removeMember, transferOwner } from '../../api/groupApi'
import Modal from '../../components/Modal/Modal'
import { useAuthStore } from '../../stores/authStore'
import { useGroupStore } from '../../stores/groupStore'
import type { GroupDetail, GroupMember } from '../../types/api'
import dialogStyles from '../../components/GroupDialogs/GroupDialogs.module.css'
import styles from './GroupSettingsDialog.module.css'

// 지금 어떤 확인 화면을 보여 주는지. null이면 설정 첫 화면.
// "kind"로 종류를 나누고, 멤버가 필요한 확인에만 member를 붙인다 (TypeScript의 "구별된 유니온")
type Confirm =
  | { kind: 'leave' }
  | { kind: 'delete' }
  | { kind: 'remove'; member: GroupMember }
  | { kind: 'transfer'; member: GroupMember }
  | null

type Props = {
  group: GroupDetail
  onChanged: (group: GroupDetail) => void // 방장 넘기기·내보내기·코드 재발급 뒤 바뀐 그룹 상세를 부모에게 알린다
  onClose: () => void
}

// "그룹 설정" 창. 모두: 그룹 나가기. 방장만: 멤버 관리(내보내기, 방장 넘기기), 초대 코드 재발급, 그룹 삭제.
// 확인 창을 창 위에 또 띄우지 않고, 같은 창의 내용을 확인 화면으로 바꿔 보여 준다 (confirm state)
function GroupSettingsDialog({ group, onChanged, onClose }: Props) {
  const navigate = useNavigate()
  const myId = useAuthStore((s) => s.user?.id)
  const loadGroups = useGroupStore((s) => s.loadGroups)
  const upsertGroup = useGroupStore((s) => s.upsertGroup)

  const [confirm, setConfirm] = useState<Confirm>(null)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null) // 성공 안내 (예: "새 초대 코드로 바꿨어요")
  const [isWorking, setIsWorking] = useState(false)
  const [typedName, setTypedName] = useState('') // 그룹 삭제 확인용으로 입력한 이름

  const isOwner = group.myRole === 'OWNER'

  // 확인 화면을 열고 닫을 때 이전 문구를 지운다
  function openConfirm(next: Confirm) {
    setConfirm(next)
    setError(null)
    setNotice(null)
    setTypedName('')
  }

  // 서버 요청을 하나 실행한다: 진행 중 표시 → 실패하면 서버 문구(409 등)를 그대로 보여 준다
  async function run(action: () => Promise<void>) {
    setIsWorking(true)
    setError(null)
    try {
      await action()
    } catch (e) {
      setError(e instanceof ApiError ? e.message : '요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.')
    } finally {
      setIsWorking(false)
    }
  }

  // 그룹이 바뀌는 작업(넘기기·내보내기·재발급) 뒤: 화면과 왼쪽 메뉴의 그룹 정보를 바꿔 끼우고 첫 화면으로
  function applyChange(updated: GroupDetail, message: string) {
    onChanged(updated)
    upsertGroup(updated)
    setConfirm(null)
    setNotice(message)
  }

  // 그룹을 떠나는 작업(나가기·삭제) 뒤: 왼쪽 메뉴 목록을 서버에서 다시 받고 메인 화면으로
  async function leaveToMain() {
    await loadGroups()
    onClose()
    navigate('/')
  }

  function handleDelete(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    run(async () => {
      await deleteGroup(group.id, typedName)
      await leaveToMain()
    })
  }

  // ── 확인 화면들 ──

  if (confirm?.kind === 'leave') {
    return (
      <Modal title="그룹 나가기" onClose={onClose}>
        <p className={styles.message}>
          <strong>{group.name}</strong>에서 나갈까요? 올린 문서와 풀이 기록은 그룹에 남아요. 다시 들어오려면 초대 코드가
          필요해요.
        </p>
        {error && <p className={dialogStyles.error}>{error}</p>}
        <ConfirmActions
          label="나가기"
          workingLabel="나가는 중…"
          isWorking={isWorking}
          danger
          onCancel={() => openConfirm(null)}
          onConfirm={() => run(async () => {
            await leaveGroup(group.id)
            await leaveToMain()
          })}
        />
      </Modal>
    )
  }

  if (confirm?.kind === 'remove') {
    const { member } = confirm
    return (
      <Modal title="멤버 내보내기" onClose={onClose}>
        <p className={styles.message}>
          <strong>{member.nickname}</strong> 님을 내보낼까요? 다시 들어오지 못하게 초대 코드도 새로 바뀌어요. 다른
          사람을 초대하려면 새 코드를 알려 주세요.
        </p>
        {error && <p className={dialogStyles.error}>{error}</p>}
        <ConfirmActions
          label="내보내기"
          workingLabel="내보내는 중…"
          isWorking={isWorking}
          danger
          onCancel={() => openConfirm(null)}
          onConfirm={() => run(async () => {
            const updated = await removeMember(group.id, member.userId)
            applyChange(updated, `${member.nickname} 님을 내보내고 초대 코드를 새로 바꿨어요.`)
          })}
        />
      </Modal>
    )
  }

  if (confirm?.kind === 'transfer') {
    const { member } = confirm
    return (
      <Modal title="방장 넘기기" onClose={onClose}>
        <p className={styles.message}>
          <strong>{member.nickname}</strong> 님에게 방장을 넘길까요? 넘기면 나는 일반 멤버가 되고, 멤버 관리·초대 코드
          재발급·그룹 삭제를 할 수 없어요.
        </p>
        {error && <p className={dialogStyles.error}>{error}</p>}
        <ConfirmActions
          label="넘기기"
          workingLabel="넘기는 중…"
          isWorking={isWorking}
          onCancel={() => openConfirm(null)}
          onConfirm={() => run(async () => {
            const updated = await transferOwner(group.id, member.userId)
            applyChange(updated, `${member.nickname} 님이 새 방장이 됐어요.`)
          })}
        />
      </Modal>
    )
  }

  if (confirm?.kind === 'delete') {
    // 이름을 똑같이 입력해야 삭제 버튼이 켜진다 (서버도 한 번 더 확인한다)
    const matches = typedName.trim() === group.name
    return (
      <Modal title="그룹 삭제" onClose={onClose}>
        <form className={dialogStyles.form} onSubmit={handleDelete}>
          <p className={styles.message}>
            그룹의 <strong>문서, 요약, 퀴즈, 풀이 기록, 채팅 기록이 모두 지워지고 되돌릴 수 없어요.</strong> 멤버{' '}
            {group.memberCount}명 모두 이 그룹을 더 이상 볼 수 없어요.
          </p>
          <div className={dialogStyles.field}>
            <label htmlFor="confirm-group-name" className={dialogStyles.label}>
              확인을 위해 그룹 이름 <strong>{group.name}</strong>을 입력해 주세요
            </label>
            <input
              id="confirm-group-name"
              className={dialogStyles.input}
              value={typedName}
              onChange={(e) => setTypedName(e.target.value)}
              autoComplete="off"
              autoFocus
            />
          </div>
          {error && <p className={dialogStyles.error}>{error}</p>}
          <div className={dialogStyles.actions}>
            <button type="button" className={dialogStyles.cancel} onClick={() => openConfirm(null)}>
              취소
            </button>
            <button type="submit" className={styles.danger} disabled={!matches || isWorking}>
              {isWorking ? '삭제하는 중…' : '그룹 삭제'}
            </button>
          </div>
        </form>
      </Modal>
    )
  }

  // ── 설정 첫 화면 ──

  return (
    <Modal title="그룹 설정" onClose={onClose}>
      <div className={styles.sections}>
        {notice && <p className={styles.notice}>{notice}</p>}
        {error && <p className={dialogStyles.error}>{error}</p>}

        {isOwner && (
          <section className={styles.section}>
            <h3 className={styles.sectionTitle}>멤버 관리</h3>
            <ul className={styles.members}>
              {group.members.map((m) => (
                <li key={m.userId} className={styles.member}>
                  <span className={styles.memberName}>
                    {m.nickname}
                    {m.role === 'OWNER' && <span className={styles.ownerBadge}>방장</span>}
                    {m.userId === myId && <span className={styles.me}>나</span>}
                  </span>
                  {/* 나(방장) 자신에게는 버튼을 보여 주지 않는다 */}
                  {m.userId !== myId && (
                    <span className={styles.memberActions}>
                      <button type="button" className={styles.smallButton}
                        onClick={() => openConfirm({ kind: 'transfer', member: m })}>
                        방장 넘기기
                      </button>
                      <button type="button" className={`${styles.smallButton} ${styles.smallDanger}`}
                        onClick={() => openConfirm({ kind: 'remove', member: m })}>
                        내보내기
                      </button>
                    </span>
                  )}
                </li>
              ))}
            </ul>
          </section>
        )}

        {isOwner && (
          <section className={styles.section}>
            <h3 className={styles.sectionTitle}>초대 코드</h3>
            <div className={styles.row}>
              <p className={styles.help}>
                지금 코드 <code className={styles.code}>{group.inviteCode}</code>. 새로 만들면 이전 코드로는 들어올 수
                없어요.
              </p>
              <button type="button" className={styles.smallButton} disabled={isWorking}
                onClick={() => run(async () => {
                  const updated = await reissueInviteCode(group.id)
                  applyChange(updated, `새 초대 코드 ${updated.inviteCode}로 바꿨어요.`)
                })}>
                코드 다시 만들기
              </button>
            </div>
          </section>
        )}

        <section className={styles.section}>
          <h3 className={styles.sectionTitle}>그룹 나가기</h3>
          <div className={styles.row}>
            <p className={styles.help}>
              {isOwner ? '방장은 다른 멤버에게 방장을 넘긴 뒤 나갈 수 있어요.' : '나가도 올린 문서와 기록은 그룹에 남아요.'}
            </p>
            <button type="button" className={`${styles.smallButton} ${styles.smallDanger}`}
              onClick={() => openConfirm({ kind: 'leave' })}>
              나가기
            </button>
          </div>
        </section>

        {isOwner && (
          <section className={`${styles.section} ${styles.dangerZone}`}>
            <h3 className={styles.sectionTitle}>그룹 삭제</h3>
            <div className={styles.row}>
              <p className={styles.help}>그룹과 그 안의 문서·퀴즈·기록을 모두 지워요. 되돌릴 수 없어요.</p>
              <button type="button" className={`${styles.smallButton} ${styles.smallDanger}`}
                onClick={() => openConfirm({ kind: 'delete' })}>
                삭제
              </button>
            </div>
          </section>
        )}
      </div>
    </Modal>
  )
}

// 확인 화면 아래의 [취소] [확인] 버튼 한 쌍. danger면 확인 버튼을 빨간색으로
function ConfirmActions(props: {
  label: string
  workingLabel: string
  isWorking: boolean
  danger?: boolean // ?: 넘기지 않아도 되는 값 (없으면 undefined → false처럼 동작)
  onCancel: () => void
  onConfirm: () => void
}) {
  return (
    <div className={dialogStyles.actions}>
      <button type="button" className={dialogStyles.cancel} onClick={props.onCancel}>
        취소
      </button>
      <button
        type="button"
        className={props.danger ? styles.danger : dialogStyles.submit}
        disabled={props.isWorking}
        onClick={props.onConfirm}
      >
        {props.isWorking ? props.workingLabel : props.label}
      </button>
    </div>
  )
}

export default GroupSettingsDialog
