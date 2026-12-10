import { useState } from 'react'
import { NavLink } from 'react-router'
import { useAuthStore } from '../../stores/authStore'
import { useGroupStore } from '../../stores/groupStore'
import CreateGroupDialog from '../GroupDialogs/CreateGroupDialog'
import JoinGroupDialog from '../GroupDialogs/JoinGroupDialog'
import styles from './Sidebar.module.css'

// NavLink는 현재 URL과 자기 경로가 같으면 isActive=true를 넘겨준다 → 선택된 메뉴 스타일에 사용
function menuClass({ isActive }: { isActive: boolean }) {
  return isActive ? `${styles.menuItem} ${styles.active}` : styles.menuItem
}

// 왼쪽 메뉴 (DESIGN.md 4절). 그룹 목록과 로그인 정보는 저장소(Zustand)에서 바로 꺼낸다.
function Sidebar() {
  const user = useAuthStore((s) => s.user)
  const logout = useAuthStore((s) => s.logout)
  const groups = useGroupStore((s) => s.groups)
  const resetGroups = useGroupStore((s) => s.reset)

  // 지금 열려 있는 창. null이면 아무 창도 안 열림
  const [dialog, setDialog] = useState<'create' | 'join' | null>(null)

  function handleLogout() {
    resetGroups() // 다음에 로그인한 사람에게 이전 그룹 목록이 보이지 않게
    logout() // 토큰을 지우면 ProtectedRoute가 로그인 화면으로 보낸다
  }

  return (
    <aside className={styles.sidebar}>
      <NavLink to="/" className={styles.logo}>
        study<span className={styles.logoDot}>·</span>ai
      </NavLink>

      <nav className={styles.menu}>
        {/* end: "/"가 모든 경로의 앞부분과 일치하지 않도록, 정확히 "/"일 때만 선택 표시 */}
        <NavLink to="/" end className={menuClass}>
          홈
        </NavLink>
      </nav>

      <p className={styles.label}>내 스터디 그룹</p>
      <nav className={styles.menu}>
        {/* 배열.map(): 배열의 각 항목을 화면 요소로 바꾼다. key는 React가 항목을 구분하는 고유값 */}
        {groups.map((group) => (
          <NavLink key={group.id} to={`/groups/${group.id}/documents`} className={menuClass}>
            {group.name}
          </NavLink>
        ))}
        {groups.length === 0 && <p className={styles.emptyGroups}>아직 참여한 그룹이 없어요</p>}
        <button type="button" className={styles.newGroup} onClick={() => setDialog('create')}>
          ＋ 새 그룹
        </button>
        <button type="button" className={styles.joinGroup} onClick={() => setDialog('join')}>
          초대 코드로 참여
        </button>
      </nav>

      <div className={styles.profile}>
        {/* 닉네임 첫 글자를 아바타로 (?. : user가 null이면 에러 대신 undefined) */}
        <span className={styles.avatar}>{user?.nickname.charAt(0)}</span>
        <span className={styles.nickname}>{user?.nickname}</span>
        <button type="button" className={styles.logout} onClick={handleLogout}>
          로그아웃
        </button>
      </div>

      {/* 열린 창만 그린다. onClose로 setDialog(null)을 넘겨서, 창이 "닫아 줘"라고 하면 닫힌다 */}
      {dialog === 'create' && <CreateGroupDialog onClose={() => setDialog(null)} />}
      {dialog === 'join' && <JoinGroupDialog onClose={() => setDialog(null)} />}
    </aside>
  )
}

export default Sidebar
