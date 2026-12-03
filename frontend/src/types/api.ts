// 백엔드 API 응답 모양 (DESIGN.md 5절). 백엔드 DTO가 생기면 그것과 맞춘다.

// 문서 처리 상태: 이 세 문자열 중 하나만 허용하는 "유니온 타입"
export type DocumentStatus = 'DONE' | 'PROCESSING' | 'FAILED'

// GET /api/groups/me
export type Group = {
  id: number
  name: string
}

// GET /api/documents/recent
export type RecentDocument = {
  id: number
  fileName: string
  groupName: string
  uploadedAt: string // ISO 날짜 문자열 (예: "2026-12-02T14:30:00")
  status: DocumentStatus
}

// GET /api/chat/recent
export type RecentQuestion = {
  documentId: number
  documentName: string
  question: string
}

// "이어서 공부하기" 블록에 쓸 마지막 학습 정보 (API 미정, 지금은 목업)
export type LastStudy = {
  documentId: number
  documentName: string
  groupName: string
  lastQuestion: string
}
