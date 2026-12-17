import { useEffect, useState } from 'react'
import { Link, Outlet } from 'react-router'
import { useUnreadPolling } from '../../hooks/useUnreadPolling'
import { useGroupStore } from '../../stores/groupStore'
import NotificationBell from '../NotificationBell/NotificationBell'
import Sidebar from '../Sidebar/Sidebar'
import styles from './AppShell.module.css'

// 공통 레이아웃 (DESIGN.md 4절, 7절): 왼쪽 메뉴 + 오른쪽 본문
// 폰(768px 미만)에서는 왼쪽 메뉴를 숨기고, 상단 바의 ☰ 버튼으로 여는 서랍 메뉴로 바뀐다.
// 숨기고 보이는 건 CSS(미디어쿼리)가 하고, 여기서는 "서랍이 열려 있는가"만 기억한다. 데스크톱에서는 이 값을 쓰지 않는다.
// 내 그룹 목록은 화면이 처음 나타날 때 저장소(groupStore)로 불러온다. Sidebar는 저장소에서 목록을 꺼내 그린다.
function AppShell() {
  const loadGroups = useGroupStore((s) => s.loadGroups)
  const [isMenuOpen, setIsMenuOpen] = useState(false)

  useEffect(() => {
    loadGroups()
  }, [loadGroups])

  // 안 읽은 알림 개수를 60초마다 확인 (탭이 보일 때만). 로그인한 화면은 모두 이 레이아웃 안이라 여기서 한 번만 켠다
  useUnreadPolling()

  // 서랍이 열려 있을 때만 Esc 키로 닫기 (Modal과 같은 방식)
  useEffect(() => {
    if (!isMenuOpen) return
    function handleKey(e: KeyboardEvent) {
      if (e.key === 'Escape') setIsMenuOpen(false)
    }
    window.addEventListener('keydown', handleKey)
    return () => window.removeEventListener('keydown', handleKey)
  }, [isMenuOpen])

  return (
    <div className={styles.shell}>
      {/* 폰에서만 보이는 상단 바 (데스크톱에서는 CSS로 숨김) */}
      <header className={styles.mobileBar}>
        <button
          type="button"
          className={styles.menuButton}
          onClick={() => setIsMenuOpen(true)}
          aria-label="메뉴 열기"
          aria-expanded={isMenuOpen} // 화면 낭독기에 "메뉴가 열려 있음/닫혀 있음"을 알린다
          aria-controls="app-sidebar"
        >
          {/* 햄버거 아이콘: 가로줄 세 개 */}
          <span className={styles.menuIcon} aria-hidden="true" />
        </button>
        <Link to="/" className={styles.logo}>
          study<span className={styles.logoDot}>·</span>ai
        </Link>
        {/* 폰: 종은 상단 바 오른쪽 끝 */}
        <span className={styles.barEnd}>
          <NotificationBell />
        </span>
      </header>

      {/* 서랍이 열려 있을 때 뒤를 어둡게 덮는 막. 누르면 닫힌다 */}
      {isMenuOpen && <div className={styles.backdrop} onClick={() => setIsMenuOpen(false)} />}

      {/* onNavigate: 메뉴 항목을 누르면 서랍을 닫는다 (데스크톱에서는 닫혀도 아무 변화가 없다) */}
      <Sidebar isOpen={isMenuOpen} onNavigate={() => setIsMenuOpen(false)} />

      <main className={styles.content}>
        {/* Outlet: App.tsx에서 이 레이아웃 안쪽에 둔 Route의 화면이 여기에 그려진다 */}
        <Outlet />
      </main>
    </div>
  )
}

export default AppShell
