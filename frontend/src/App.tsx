import { Route, Routes } from 'react-router'
import AppShell from './components/AppShell/AppShell'
import MainPage from './pages/MainPage/MainPage'
import GroupDocumentsPage from './pages/GroupDocumentsPage/GroupDocumentsPage'
import DocumentDetailPage from './pages/DocumentDetailPage/DocumentDetailPage'

// 라우트 표: "이 URL이면 이 컴포넌트를 보여줘"를 한곳에 모아 둔다.
function App() {
  return (
    <Routes>
      {/* 왼쪽 메뉴가 있는 화면들: AppShell이 공통 틀이고, 안쪽 Route가 본문(<Outlet />) 자리에 들어간다 */}
      <Route element={<AppShell />}>
        <Route path="/" element={<MainPage />} />
        {/* :groupId 처럼 콜론으로 시작하는 부분은 URL 파라미터 (예: /groups/1/documents → groupId = "1") */}
        <Route path="/groups/:groupId/documents" element={<GroupDocumentsPage />} />
      </Route>

      {/* 문서 상세 + 채팅은 왼쪽 메뉴 없이 상단 바만 쓰므로 AppShell 밖에 둔다 (DESIGN.md 1절) */}
      <Route path="/documents/:documentId" element={<DocumentDetailPage />} />
    </Routes>
  )
}

export default App
