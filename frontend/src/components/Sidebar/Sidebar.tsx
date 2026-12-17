import { useState } from 'react'
import { NavLink } from 'react-router'
import { useAuthStore } from '../../stores/authStore'
import { useGroupStore } from '../../stores/groupStore'
import { useNotificationStore } from '../../stores/notificationStore'
import NotificationBell from '../NotificationBell/NotificationBell'
import CreateGroupDialog from '../GroupDialogs/CreateGroupDialog'
import JoinGroupDialog from '../GroupDialogs/JoinGroupDialog'
import styles from './Sidebar.module.css'

// NavLink는 현재 URL과 자기 경로가 같으면 isActive=true를 넘겨준다 → 선택된 메뉴 스타일에 사용
function menuClass({ isActive }: { isActive: boolean }) {
  return isActive ? `${styles.menuItem} ${styles.active}` : styles.menuItem
}

type SidebarProps = {
  isOpen: boolean // 폰에서 서랍이 열려 있는지 (데스크톱에서는 늘 보이므로 쓰지 않는다)
  onNavigate: () => void // 메뉴 항목을 눌렀을 때: 폰에서 서랍을 닫는다
}

// 왼쪽 메뉴 (DESIGN.md 4절). 그룹 목록과 로그인 정보는 저장소(Zustand)에서 바로 꺼낸다.
// 폰에서는 같은 메뉴가 왼쪽에서 밀려 나오는 서랍이 된다 (모양은 CSS 미디어쿼리가 바꾼다)
function Sidebar({ isOpen, onNavigate }: SidebarProps) {
  const user = useAuthStore((s) => s.user)
  const logout = useAuthStore((s) => s.logout)
  const groups = useGroupStore((s) => s.groups)
  const isGroupsLoaded = useGroupStore((s) => s.isLoaded)
  const resetGroups = useGroupStore((s) => s.reset)
  const resetNotifications = useNotificationStore((s) => s.reset)

  // 지금 열려 있는 창. null이면 아무 창도 안 열림
  const [dialog, setDialog] = useState<'create' | 'join' | null>(null)

  // 새 그룹·초대 코드 창을 열 때도 서랍은 닫는다 (창은 화면 가운데에 따로 뜬다)
  function openDialog(kind: 'create' | 'join') {
    onNavigate()
    setDialog(kind)
  }

  function handleLogout() {
    resetGroups() // 다음에 로그인한 사람에게 이전 그룹 목록이 보이지 않게
    resetNotifications() // 이전 사람의 알림 개수도
    logout() // 토큰을 지우면 ProtectedRoute가 로그인 화면으로 보낸다
  }

  return (
    <aside id="app-sidebar" className={isOpen ? `${styles.sidebar} ${styles.open}` : styles.sidebar}>
      {/* 로고 + 종 (넓은 화면). 폰 서랍에서는 종을 숨긴다: 폰은 상단 바에 따로 있다 */}
      <div className={styles.top}>
        <NavLink to="/" className={styles.logo} onClick={onNavigate}>
          study<span className={styles.logoDot}>·</span>ai
        </NavLink>
        <span className={styles.bell}>
          <NotificationBell />
        </span>
      </div>

      <nav className={styles.menu}>
        {/* end: "/"가 모든 경로의 앞부분과 일치하지 않도록, 정확히 "/"일 때만 선택 표시 */}
        <NavLink to="/" end className={menuClass} onClick={onNavigate}>
          홈
        </NavLink>
      </nav>

      <p className={styles.label}>내 스터디 그룹</p>
      <nav className={styles.menu}>
        {/* 배열.map(): 배열의 각 항목을 화면 요소로 바꾼다. key는 React가 항목을 구분하는 고유값 */}
        {groups.map((group) => (
          <NavLink key={group.id} to={`/groups/${group.id}/documents`} className={menuClass} onClick={onNavigate}>
            {group.name}
          </NavLink>
        ))}
        {isGroupsLoaded && groups.length === 0 && <p className={styles.emptyGroups}>아직 참여한 그룹이 없어요</p>}
        <button type="button" className={styles.newGroup} onClick={() => openDialog('create')}>
          ＋ 새 그룹
        </button>
        <button type="button" className={styles.joinGroup} onClick={() => openDialog('join')}>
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
