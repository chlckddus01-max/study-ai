import { Route, Routes } from 'react-router'
import AppShell from './components/AppShell/AppShell'
import ProtectedRoute from './components/ProtectedRoute/ProtectedRoute'
import LoginPage from './pages/AuthPage/LoginPage'
import SignupPage from './pages/AuthPage/SignupPage'
import MainPage from './pages/MainPage/MainPage'
import GroupDocumentsPage from './pages/GroupDocumentsPage/GroupDocumentsPage'
import DocumentDetailPage from './pages/DocumentDetailPage/DocumentDetailPage'
import QuizPage from './pages/QuizPage/QuizPage'

// 라우트 표: "이 URL이면 이 컴포넌트를 보여줘"를 한곳에 모아 둔다.
function App() {
  return (
    <Routes>
      {/* 로그인 없이 볼 수 있는 화면 */}
      <Route path="/login" element={<LoginPage />} />
      <Route path="/signup" element={<SignupPage />} />

      {/* ProtectedRoute 안쪽은 로그인해야 볼 수 있다. 로그인 안 했으면 /login으로 이동 */}
      <Route element={<ProtectedRoute />}>
        {/* 왼쪽 메뉴가 있는 화면들: AppShell이 공통 틀이고, 안쪽 Route가 본문(<Outlet />) 자리에 들어간다 */}
        <Route element={<AppShell />}>
          <Route path="/" element={<MainPage />} />
          {/* :groupId 처럼 콜론으로 시작하는 부분은 URL 파라미터 (예: /groups/1/documents → groupId = "1") */}
          <Route path="/groups/:groupId/documents" element={<GroupDocumentsPage />} />
        </Route>

        {/* 문서 상세 + 채팅은 왼쪽 메뉴 없이 상단 바만 쓰므로 AppShell 밖에 둔다 (DESIGN.md 1절) */}
        <Route path="/documents/:documentId" element={<DocumentDetailPage />} />
        {/* 퀴즈 풀기·결과도 문서 상세처럼 상단 바만 쓴다 */}
        <Route path="/quizzes/:quizId" element={<QuizPage />} />
      </Route>
    </Routes>
  )
}

export default App
