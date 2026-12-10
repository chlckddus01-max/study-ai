import { useEffect } from 'react'
import { Outlet } from 'react-router'
import { useGroupStore } from '../../stores/groupStore'
import Sidebar from '../Sidebar/Sidebar'
import styles from './AppShell.module.css'

// 공통 레이아웃 (DESIGN.md 4절): 왼쪽 메뉴 + 오른쪽 본문
// 내 그룹 목록은 화면이 처음 나타날 때 저장소(groupStore)로 불러온다. Sidebar는 저장소에서 목록을 꺼내 그린다.
function AppShell() {
  const loadGroups = useGroupStore((s) => s.loadGroups)

  useEffect(() => {
    loadGroups()
  }, [loadGroups])

  return (
    <div className={styles.shell}>
      <Sidebar />

      <main className={styles.content}>
        {/* Outlet: App.tsx에서 이 레이아웃 안쪽에 둔 Route의 화면이 여기에 그려진다 */}
        <Outlet />
      </main>
    </div>
  )
}

export default AppShell
