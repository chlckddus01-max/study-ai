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

// GET /api/groups/:groupId/documents (API 미정, 지금은 목업)
// ?: 있어도 되고 없어도 되는 "선택" 필드. 상태에 따라 필요한 값만 채운다.
export type GroupDocument = {
  id: number
  fileName: string
  uploaderName: string // 올린 사람
  uploadedAt: string
  pageCount: number
  status: DocumentStatus
  progress?: number // PROCESSING일 때 진행률 0~100
  errorMessage?: string // FAILED일 때 실패 이유
}

// GET /api/documents/:documentId (API 미정, 지금은 목업)
export type DocumentDetail = {
  id: number
  fileName: string
  groupId: number
  groupName: string
  pageCount: number
  fileUrl: string // PDF 파일 주소
}

// 채팅 메시지 한 개. role로 "내 질문"과 "AI 답변"을 구분한다.
export type ChatMessage = {
  id: number
  role: 'user' | 'assistant'
  text: string
  sources?: number[] // AI 답변의 출처 페이지 번호 (예: [12, 15])
}
