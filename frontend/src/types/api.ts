// 백엔드 API 응답 모양 (DESIGN.md 5절). 백엔드 DTO가 생기면 그것과 맞춘다.

// 로그인한 사용자 (backend의 UserResponse.java)
export type User = {
  id: number
  email: string
  nickname: string
}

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

// GET /api/documents (화면용으로 바꾼 모양. groupApi.ts의 toGroupDocument 참고)
// ?: 있어도 되고 없어도 되는 "선택" 필드. 상태에 따라 필요한 값만 채운다.
export type GroupDocument = {
  id: number
  fileName: string
  uploaderName: string // 올린 사람
  uploadedAt: string
  pageCount: number
  status: DocumentStatus
  progress?: number // PROCESSING일 때 진행률 0~100 (서버가 임베딩 진행에 따라 올린다)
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

// 주요 개념 하나 (요약 결과 안에 들어 있음)
export type KeyConcept = {
  name: string
  description: string
}

// POST /api/documents/:documentId/summary (backend의 SummaryResponse.java)
export type DocumentSummary = {
  documentId: number
  summary: string[] // 핵심 요약 3~5줄
  concepts: KeyConcept[] // 주요 개념 목록
  chunkCount: number // 몇 묶음으로 나눠 요약했는지 (1이면 한 번에)
  createdAt: string
  cached: boolean // true면 저장돼 있던 요약 (이번에 AI를 부르지 않음)
}
