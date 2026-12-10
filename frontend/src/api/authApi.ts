// 가입·로그인 API (backend의 AuthController)
import type { User } from '../types/api'
import { apiJson } from './client'

export type LoginResponse = {
  accessToken: string
  user: User
}

// POST /api/auth/signup → 201 + 사용자 정보. 실패: 400(형식, field 포함), 409(이미 가입된 이메일)
export function signup(email: string, password: string, nickname: string): Promise<User> {
  return apiJson<User>('/api/auth/signup', {
    method: 'POST',
    body: { email, password, nickname },
    fallback: '가입하지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}

// POST /api/auth/login → { accessToken, user }. 실패: 401(이메일 또는 비밀번호가 맞지 않음)
export function login(email: string, password: string): Promise<LoginResponse> {
  return apiJson<LoginResponse>('/api/auth/login', {
    method: 'POST',
    body: { email, password },
    fallback: '로그인하지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}
