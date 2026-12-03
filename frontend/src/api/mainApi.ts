// 메인 화면이 쓰는 데이터 가져오기 함수 (DESIGN.md 5절의 API 목록).
// 지금은 목업을 돌려주고, 백엔드가 생기면 함수 안쪽만 fetch로 바꾸면 된다.
// 화면 컴포넌트는 이 함수들만 부르므로, 바꿔도 화면 코드는 그대로다.
import { mockGroups, mockLastStudy, mockRecentDocuments, mockRecentQuestions } from '../mocks/mainData'
import type { Group, LastStudy, RecentDocument, RecentQuestion } from '../types/api'

// 목업도 실제 API처럼 Promise(나중에 값이 오는 약속)로 돌려준다.
// 그래야 fetch로 바꿀 때 함수를 부르는 쪽 코드를 고치지 않아도 된다.
function mockResponse<T>(data: T): Promise<T> {
  return new Promise((resolve) => setTimeout(() => resolve(data), 200)) // 200ms 네트워크 지연 흉내
}

// 백엔드가 생기면 예: return fetch('/api/groups/me').then((res) => res.json())
export function fetchMyGroups(): Promise<Group[]> {
  return mockResponse(mockGroups)
}

// GET /api/documents/recent
export function fetchRecentDocuments(): Promise<RecentDocument[]> {
  return mockResponse(mockRecentDocuments)
}

// GET /api/chat/recent
export function fetchRecentQuestions(): Promise<RecentQuestion[]> {
  return mockResponse(mockRecentQuestions)
}

// "이어서 공부하기" 블록용 (API 미정)
export function fetchLastStudy(): Promise<LastStudy> {
  return mockResponse(mockLastStudy)
}
