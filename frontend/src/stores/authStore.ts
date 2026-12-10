// 로그인 상태 저장소 (Zustand).
//
// Zustand: 여러 컴포넌트가 함께 쓰는 값을 "컴포넌트 밖"에 두는 작은 상태 관리 라이브러리.
//  - useState는 그 컴포넌트 안에서만 쓸 수 있다. 로그인 정보는 왼쪽 메뉴(이름 표시), ProtectedRoute(로그인 확인),
//    API 호출(토큰 붙이기)이 모두 필요하므로 한곳에 모아 둔다.
//  - 컴포넌트에서: const user = useAuthStore((s) => s.user)  → user가 바뀌면 그 컴포넌트만 다시 그려진다
//  - 컴포넌트 밖(일반 함수)에서: useAuthStore.getState().token  → 지금 값을 바로 읽는다 (api/client.ts가 이렇게 쓴다)
//
// 새로고침하면 메모리의 값은 사라지므로 localStorage(브라우저에 남는 저장 공간)에도 같이 저장한다.
import { create } from 'zustand'
import type { User } from '../types/api'

const STORAGE_KEY = 'study-ai.auth'

type AuthState = {
  token: string | null
  user: User | null
  login: (token: string, user: User) => void
  logout: () => void
}

type Saved = { token: string; user: User }

// JWT 가운데 부분(payload)에서 만료 시각(exp, 초 단위)을 읽는다.
// payload는 암호화가 아니라 base64url 인코딩이라 브라우저에서도 읽을 수 있다. (위조 검사는 서버가 한다)
function isExpired(token: string): boolean {
  try {
    const base64 = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const payload = JSON.parse(atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '=')))
    return typeof payload.exp !== 'number' || payload.exp * 1000 <= Date.now()
  } catch {
    return true // 형식이 이상하면 만료로 본다
  }
}

// 앱을 처음 열 때 localStorage에서 꺼낸다. 만료된 토큰이면 버린다 → 로그인 화면으로
function loadSaved(): Saved | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const saved: Saved = JSON.parse(raw)
    if (!saved.token || isExpired(saved.token)) {
      localStorage.removeItem(STORAGE_KEY)
      return null
    }
    return saved
  } catch {
    return null
  }
}

const saved = loadSaved()

// create((set) => ({ ...처음 값, ...값을 바꾸는 함수 }))
// set({ ... }): 저장소 값을 바꾼다 → 이 값을 쓰는 컴포넌트가 다시 그려진다
export const useAuthStore = create<AuthState>((set) => ({
  token: saved?.token ?? null,
  user: saved?.user ?? null,

  login: (token, user) => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ token, user }))
    set({ token, user })
  },

  logout: () => {
    localStorage.removeItem(STORAGE_KEY)
    set({ token: null, user: null })
  },
}))
