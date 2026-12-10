// 메인 화면(홈)이 쓰는 API 함수. 모두 "로그인한 나" 기준이라 주소가 /api/me/... 이다.
// 그룹 목록은 groupApi.ts의 fetchMyGroups.
import { apiFetch, apiJson, toApiError } from './client'
import type { RecentDocument, RecentQuestion } from '../types/api'

// GET /api/me/recent-documents — 내가 속한 모든 그룹의 최근 문서 5개 (그룹 이름 포함)
export function fetchRecentDocuments(): Promise<RecentDocument[]> {
  return apiJson<RecentDocument[]>('/api/me/recent-documents', { fallback: '최근 문서를 불러오지 못했어요.' })
}

// GET /api/me/recent-questions — 내가 최근에 한 질문 5개 (문서 이름 포함)
export function fetchRecentQuestions(): Promise<RecentQuestion[]> {
  return apiJson<RecentQuestion[]>('/api/me/recent-questions', { fallback: '최근 질문을 불러오지 못했어요.' })
}

// GET /api/me/continue — "이어서 공부하기": 마지막으로 질문한 문서와 그 질문.
// 아직 질문한 적이 없으면 서버가 204(No Content, 본문 없음)를 준다 → null로 돌려준다.
// (본문이 없는데 res.json()을 부르면 에러가 나서 apiJson 대신 직접 확인한다)
export async function fetchContinueStudy(): Promise<RecentQuestion | null> {
  const res = await apiFetch('/api/me/continue')
  if (res.status === 204) return null
  if (!res.ok) throw await toApiError(res, '마지막 학습 기록을 불러오지 못했어요.')
  return res.json()
}
