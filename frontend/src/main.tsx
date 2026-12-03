import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import './styles/tokens.css'
import './styles/global.css'
import App from './App.tsx'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    {/* BrowserRouter: 주소창 URL을 감시하다가, URL이 바뀌면 그에 맞는 화면을 다시 그린다 */}
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </StrictMode>,
)
