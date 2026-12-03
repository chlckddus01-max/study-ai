import { useEffect, useState } from 'react'
import { Outlet } from 'react-router'
import { fetchMyGroups } from '../../api/mainApi'
import Sidebar from '../Sidebar/Sidebar'
import type { Group } from '../../types/api'
import styles from './AppShell.module.css'

// 공통 레이아웃 (DESIGN.md 4절): 왼쪽 메뉴 + 오른쪽 본문
// 그룹 목록은 여기서 가져와 Sidebar에 props로 넘긴다. Sidebar는 받은 목록을 그리기만 한다.
function AppShell() {
  // 메인 화면과 같은 방식: 빈 배열로 시작 → 데이터가 오면 set → 화면 다시 그리기
  const [groups, setGroups] = useState<Group[]>([])

  useEffect(() => {
    fetchMyGroups().then(setGroups)
  }, [])

  return (
    <div className={styles.shell}>
      <Sidebar groups={groups} />

      <main className={styles.content}>
        {/* Outlet: App.tsx에서 이 레이아웃 안쪽에 둔 Route의 화면이 여기에 그려진다 */}
        <Outlet />
      </main>
    </div>
  )
}

export default AppShell
