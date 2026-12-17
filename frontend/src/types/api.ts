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

// ── 퀴즈 (backend의 quiz/QuizResponses.java) ──

// 퀴즈 목록 한 줄. myBestScore: 내 최고 점수 (아직 안 풀었으면 null)
export type QuizSummary = {
  id: number
  documentId: number
  documentName: string
  questionCount: number
  createdAt: string
  createdByNickname: string | null
  myBestScore: number | null
  myAttemptCount: number
}

// GET /api/quizzes/:quizId — 푸는 화면용. 정답·해설은 서버가 아예 보내지 않는다
export type QuizView = {
  id: number
  documentId: number
  documentName: string
  questionCount: number
  questions: QuizQuestion[]
}

export type QuizQuestion = {
  id: number
  orderNo: number // 1부터
  question: string
  options: string[] // 보기 4개
  hasHint: boolean // 1단계 글 힌트가 있는 문제인지 (예전에 만든 퀴즈는 false → 바로 2단계 근거 페이지로)
  hint: string | null // 이번 풀이에서 이미 받은 1단계 글 힌트 (새로고침해도 다시 보이게). 안 받았으면 null
  hintPage: number | null // 이번 풀이에서 이미 받은 2단계 근거 페이지. 안 받았으면 null
}

// POST /api/quizzes/:quizId/questions/:questionId/hint
export type HintResponse = {
  questionId: number
  hint: string
}

// POST /api/quizzes/:quizId/questions/:questionId/source-hint — 2단계: 근거 페이지 번호
export type SourceHintResponse = {
  questionId: number
  sourcePage: number
}

// POST /api/quizzes/:quizId/attempts — 제출하면 오는 채점 결과
export type QuizResult = {
  attemptId: number
  quizId: number
  documentId: number
  score: number // 맞힌 개수
  total: number
  results: QuestionResult[]
}

// "QuizQuestion & { ... }": 문제 정보에 채점 정보를 더한 타입. id 대신 questionId라서 Omit으로 id를 뺐다
// 힌트 관련 칸(hasHint 등)도 결과에는 없어서 함께 뺀다
export type QuestionResult = Omit<QuizQuestion, 'id' | 'hasHint' | 'hint' | 'hintPage'> & {
  questionId: number
  selectedIndex: number | null // 내가 고른 보기 (안 골랐으면 null)
  answerIndex: number // 정답 보기
  correct: boolean
  explanation: string
  sourcePage: number // 근거 페이지
  hintLevel: 0 | 1 | 2 // 받은 힌트 단계: 0 안 씀, 1 글 힌트, 2 근거 페이지까지 (점수와는 상관없음)
}

// ── 학습 현황 (backend의 stats 패키지) ──

// 한 기간의 활동량. averageScore: 제출마다 (맞힌 수 / 문제 수 × 100)의 평균 %. 푼 적이 없으면 null
export type Activity = {
  quizCount: number // 푼 퀴즈 수 (같은 퀴즈를 여러 번 풀어도 1)
  attemptCount: number // 제출 횟수
  averageScore: number | null
  questionCount: number // AI에게 한 질문 수
  hintRate: number | null // 푼 문제 중 힌트를 한 단계라도 받은 비율(%). 푼 문제가 없으면 null
}

// GET /api/groups/:groupId/stats — 멤버별 학습 현황 (이 그룹 문서로 한 활동만)
export type GroupStats = {
  groupId: number
  recentSince: string
  members: MemberStats[]
}

export type MemberStats = {
  userId: number
  nickname: string
  role: GroupRole
  me: boolean // 나인지 (표에서 강조)
  total: Activity // 전체
  recent: Activity // 최근 7일
  lastActivityAt: string | null
}

// GET /api/me/wrong-answers — 오답 노트 한 줄 (같은 문제는 가장 최근에 틀린 것 하나)
export type WrongAnswer = {
  questionId: number
  quizId: number
  documentId: number
  documentName: string
  groupId: number
  groupName: string
  question: string
  options: string[]
  selectedIndex: number | null // 내 답 (안 골랐으면 null)
  answerIndex: number
  explanation: string
  sourcePage: number
  answeredAt: string
}

// GET /api/me/weekly — 메인 화면 이번 주 요약 (한국 시간 월요일부터)
export type WeeklySummary = {
  weekStart: string
  quizCount: number
  attemptCount: number
  averageScore: number | null
  wrongCount: number
  questionCount: number
}

// ── 알림 ──

// GET /api/notifications 항목. link: 누르면 이동할 화면 주소 (예: /documents/12)
export type AppNotification = {
  id: number
  type: string
  title: string
  body: string
  link: string
  read: boolean
  createdAt: string // 시간대가 붙은 ISO 문자열 (예: 2026-12-17T16:30:00+09:00)
}

// nextCursor: 다음 페이지를 부를 때 넘길 값. null이면 마지막 페이지
export type NotificationPage = {
  items: AppNotification[]
  nextCursor: number | null
}
