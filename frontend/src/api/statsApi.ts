// 학습 현황 API 함수
import { apiJson } from './client'
import type { GroupStats, WeeklySummary, WrongAnswer } from '../types/api'

// GET /api/groups/:groupId/stats — 그룹 멤버별 학습 현황 (멤버만)
export function fetchGroupStats(groupId: number): Promise<GroupStats> {
  return apiJson<GroupStats>(`/api/groups/${groupId}/stats`, { fallback: '학습 현황을 불러오지 못했어요.' })
}

// GET /api/me/wrong-answers?groupId= — 내 오답 노트 (groupId를 안 주면 모든 그룹)
export function fetchWrongAnswers(groupId?: number): Promise<WrongAnswer[]> {
  // 조건부 문자열: groupId가 있을 때만 ?groupId=를 붙인다
  const query = groupId === undefined ? '' : `?groupId=${groupId}`
  return apiJson<WrongAnswer[]>(`/api/me/wrong-answers${query}`, { fallback: '오답 노트를 불러오지 못했어요.' })
}

// GET /api/me/weekly — 메인 화면 "이번 주" 요약
export function fetchWeekly(): Promise<WeeklySummary> {
  return apiJson<WeeklySummary>('/api/me/weekly', { fallback: '이번 주 기록을 불러오지 못했어요.' })
}
