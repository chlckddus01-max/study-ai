import { NavLink } from 'react-router'
import type { Group } from '../../types/api'
import styles from './Sidebar.module.css'

// props의 모양을 타입으로 정의한다. 부모(AppShell)는 이 모양대로 값을 넘겨야 하고,
// 빠뜨리거나 타입이 다르면 TypeScript가 컴파일 단계에서 알려준다.
type SidebarProps = {
  groups: Group[]
}

// NavLink는 현재 URL과 자기 경로가 같으면 isActive=true를 넘겨준다 → 선택된 메뉴 스타일에 사용
function menuClass({ isActive }: { isActive: boolean }) {
  return isActive ? `${styles.menuItem} ${styles.active}` : styles.menuItem
}

// 왼쪽 메뉴 (DESIGN.md 4절). 데이터를 직접 가져오지 않고, 받은 groups를 그리기만 한다.
// { groups }: props 객체에서 groups만 꺼내 쓰는 "구조 분해" 문법 (props.groups와 같음)
function Sidebar({ groups }: SidebarProps) {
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
        <button type="button" className={styles.newGroup}>
          ＋ 새 그룹
        </button>
      </nav>

      <div className={styles.profile}>
        <span className={styles.avatar}>나</span>
        <span>스터디원</span>
      </div>
    </aside>
  )
}

export default Sidebar
