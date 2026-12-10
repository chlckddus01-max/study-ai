// 퀴즈 API 함수. 모두 "문서가 속한 그룹의 멤버"만 쓸 수 있다 (아니면 403 → ApiError)
import { apiJson } from './client'
import type { QuizResult, QuizSummary, QuizView } from '../types/api'

// POST /api/documents/:documentId/quizzes — AI가 문제를 만든다 (보통 10~30초). 실패하면 503 + 서버 문구
export function createQuiz(documentId: number, count: number): Promise<QuizSummary> {
  return apiJson<QuizSummary>(`/api/documents/${documentId}/quizzes`, {
    method: 'POST',
    body: { count },
    fallback: '퀴즈를 만들지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}

// GET /api/documents/:documentId/quizzes — 이 문서로 만든 퀴즈 (최신순, 내 최고 점수 포함)
export function fetchDocumentQuizzes(documentId: number): Promise<QuizSummary[]> {
  return apiJson<QuizSummary[]>(`/api/documents/${documentId}/quizzes`, {
    fallback: '퀴즈 목록을 불러오지 못했어요.',
  })
}

// GET /api/groups/:groupId/quizzes — 그룹의 모든 문서 퀴즈 (그룹 화면 "퀴즈" 탭)
export function fetchGroupQuizzes(groupId: number): Promise<QuizSummary[]> {
  return apiJson<QuizSummary[]>(`/api/groups/${groupId}/quizzes`, { fallback: '퀴즈 목록을 불러오지 못했어요.' })
}

// GET /api/quizzes/:quizId — 문제와 보기 (정답 없음)
export function fetchQuiz(quizId: number): Promise<QuizView> {
  return apiJson<QuizView>(`/api/quizzes/${quizId}`, { fallback: '퀴즈를 불러오지 못했어요.' })
}

// POST /api/quizzes/:quizId/attempts — 제출하고 채점 결과 받기.
// answers: 문제 id → 고른 보기 번호(0~3). 고르지 않은 문제는 null로 보낸다 (오답 처리)
export function submitQuiz(quizId: number, answers: { questionId: number; selectedIndex: number | null }[]) {
  return apiJson<QuizResult>(`/api/quizzes/${quizId}/attempts`, {
    method: 'POST',
    body: { answers },
    fallback: '제출하지 못했어요. 다시 시도해 주세요.',
  })
}
