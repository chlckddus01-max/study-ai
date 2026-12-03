import { Outlet } from 'react-router'
import { mockGroups } from '../../mocks/mainData'
import Sidebar from '../Sidebar/Sidebar'
import styles from './AppShell.module.css'

// 공통 레이아웃 (DESIGN.md 4절): 왼쪽 메뉴 + 오른쪽 본문
// 그룹 목록 데이터는 여기서 준비해 Sidebar에 props로 넘긴다.
// 나중에 GET /api/groups/me를 붙일 때도 이 파일만 바꾸면 Sidebar는 그대로 쓸 수 있다.
function AppShell() {
  return (
    <div className={styles.shell}>
      <Sidebar groups={mockGroups} />

      <main className={styles.content}>
        {/* Outlet: App.tsx에서 이 레이아웃 안쪽에 둔 Route의 화면이 여기에 그려진다 */}
        <Outlet />
      </main>
    </div>
  )
}

export default AppShell
