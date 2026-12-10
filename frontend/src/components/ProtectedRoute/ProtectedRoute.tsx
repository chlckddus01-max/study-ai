import { Navigate, Outlet, useLocation } from 'react-router'
import { useAuthStore } from '../../stores/authStore'

// 보호된 라우트: 로그인한 사람만 안쪽 화면(<Outlet />)을 볼 수 있다.
// 로그인 안 했으면 /login으로 보내면서 "원래 가려던 주소"(state.from)를 같이 넘긴다 → 로그인 후 그 주소로 돌아온다.
//
// useAuthStore((s) => s.token): 저장소의 token만 지켜본다. 로그아웃(또는 401로 자동 로그아웃)되어
// token이 null이 되면 이 컴포넌트가 다시 그려지면서 바로 로그인 화면으로 이동한다.
function ProtectedRoute() {
  const token = useAuthStore((s) => s.token)
  const location = useLocation()

  if (!token) {
    // replace: 뒤로 가기 기록에 "보호된 화면"을 남기지 않는다 (뒤로 가기 → 다시 튕겨 나오는 반복 방지)
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <Outlet />
}

export default ProtectedRoute
