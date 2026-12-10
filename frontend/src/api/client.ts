// 모든 API 호출이 지나가는 fetch 래퍼.
//
// 하는 일 세 가지:
//  1. 주소 앞에 백엔드 주소를 붙인다 (apiUrl)
//  2. 로그인했으면 "Authorization: Bearer <토큰>" 헤더를 붙인다
//  3. 서버가 401(토큰 만료·위조)을 주면 로그아웃한다 → ProtectedRoute가 로그인 화면으로 보낸다
//
// 화면 코드는 fetch 대신 apiFetch를 부르면 위 일들을 신경 쓰지 않아도 된다.
import { useAuthStore } from '../stores/authStore'
import { apiUrl } from './config'

// 서버가 준 에러. status로 401/403/404를 구분하고, field로 어느 입력칸의 문제인지 안다 (가입·로그인 폼)
export class ApiError extends Error {
  status: number
  field?: string

  constructor(status: number, message: string, field?: string) {
    super(message)
    this.status = status
    this.field = field
  }
}

export const NETWORK_ERROR_MESSAGE = '서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.'

// 로그인 토큰이 붙은 헤더. fetch를 직접 쓰지 않는 곳(PDF 뷰어)에서도 쓴다
export function authHeaders(): Record<string, string> {
  const token = useAuthStore.getState().token
  return token ? { Authorization: `Bearer ${token}` } : {}
}

// fetch와 같은 모양으로 쓴다. 응답(Response)을 그대로 돌려주므로 SSE 스트림 읽기에도 쓸 수 있다.
// 네트워크 자체가 실패하면(서버 꺼짐 등) ApiError(0)을 던진다.
export async function apiFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const sentToken = useAuthStore.getState().token
  const headers = new Headers(init.headers)
  if (sentToken) headers.set('Authorization', `Bearer ${sentToken}`)

  let res: Response
  try {
    res = await fetch(apiUrl(path), { ...init, headers })
  } catch {
    throw new ApiError(0, NETWORK_ERROR_MESSAGE)
  }

  // 토큰을 보냈는데 401 → 토큰이 만료됐거나 잘못됨. 로그아웃하면 ProtectedRoute가 /login으로 보낸다.
  // (로그인 요청처럼 토큰 없이 보낸 요청의 401은 "비밀번호 틀림"이라 로그아웃하지 않는다)
  if (res.status === 401 && sentToken) {
    useAuthStore.getState().logout()
  }
  return res
}

// 실패 응답 → ApiError. 서버의 {"message", "field"}를 꺼내고, JSON이 아니면(예: 프록시 502) fallback 문구
export async function toApiError(res: Response, fallback: string): Promise<ApiError> {
  const body = await res.json().catch(() => null)
  return new ApiError(res.status, body?.message ?? fallback, body?.field ?? undefined)
}

// JSON을 주고받는 요청용 지름길: 성공하면 JSON을 꺼내 주고, 실패하면 ApiError를 던진다
export async function apiJson<T>(
  path: string,
  options: { method?: string; body?: unknown; fallback: string },
): Promise<T> {
  const res = await apiFetch(path, {
    method: options.method ?? 'GET',
    headers: options.body !== undefined ? { 'Content-Type': 'application/json' } : undefined,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  })
  if (!res.ok) throw await toApiError(res, options.fallback)
  return res.json()
}
