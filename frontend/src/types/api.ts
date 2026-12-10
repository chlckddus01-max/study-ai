// 백엔드 API 응답 모양 (DESIGN.md 5절). 백엔드 DTO가 생기면 그것과 맞춘다.

// 로그인한 사용자 (backend의 UserResponse.java)
export type User = {
  id: number
  email: string
  nickname: string
}

// 문서 처리 상태: 이 세 문자열 중 하나만 허용하는 "유니온 타입"
export type DocumentStatus = 'DONE' | 'PROCESSING' | 'FAILED'

// 그룹 안에서의 역할: 만든 사람 OWNER / 초대 코드로 참여한 사람 MEMBER
export type GroupRole = 'OWNER' | 'MEMBER'

// GET /api/groups/me 의 한 줄 (backend의 GroupResponses.GroupSummary)
export type Group = {
  id: number
  name: string
  description: string | null
  myRole: GroupRole
  memberCount: number
  documentCount: number
}

// GET /api/groups/:groupId (그룹 상세: 초대 코드와 멤버 목록. 멤버만 볼 수 있다)
// "Group & { ... }": Group의 필드를 전부 갖고, 거기에 아래 필드를 더한 타입
export type GroupDetail = Group & {
  inviteCode: string
  members: GroupMember[]
}

export type GroupMember = {
  userId: number
  nickname: string
  role: GroupRole
  joinedAt: string
}

// GET /api/me/recent-documents — 내 모든 그룹의 최근 문서 (backend의 home/RecentDocument.java)
export type RecentDocument = {
  id: number
  fileName: string
  groupId: number
  groupName: string
  uploadedAt: string // ISO 날짜 문자열 (예: "2026-12-02T14:30:00")
  status: DocumentStatus
}

// GET /api/me/recent-questions — 내가 최근에 한 질문 (backend의 home/RecentQuestion.java)
// GET /api/me/continue("이어서 공부하기")도 같은 모양으로 마지막 질문 하나를 준다
export type RecentQuestion = {
  documentId: number
  documentName: string
  groupName: string
  question: string
  askedAt: string
}

// GET /api/groups/:groupId/documents (화면용으로 바꾼 모양. groupApi.ts의 toGroupDocument 참고)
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

// GET /api/documents/:documentId (화면용으로 바꾼 모양)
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
