// 백엔드 API가 생기기 전까지 쓰는 목업 데이터.
// API가 준비되면 이 파일 대신 fetch로 받아오게 바꾼다.
import type { Group, LastStudy, RecentDocument, RecentQuestion } from '../types/api'

export const mockGroups: Group[] = [
  { id: 1, name: '운영체제 스터디' },
  { id: 2, name: '네트워크 기초' },
  { id: 3, name: '알고리즘 주 2회' },
]

export const mockLastStudy: LastStudy = {
  documentId: 101,
  documentName: '03_프로세스와_스레드.pdf',
  groupName: '운영체제 스터디',
  lastQuestion: '컨텍스트 스위칭 비용이 스레드에서 더 작은 이유는?',
}

export const mockRecentDocuments: RecentDocument[] = [
  { id: 101, fileName: '03_프로세스와_스레드.pdf', groupName: '운영체제 스터디', uploadedAt: '2026-12-02T14:30:00', status: 'DONE' },
  { id: 102, fileName: '04_CPU_스케줄링.pdf', groupName: '운영체제 스터디', uploadedAt: '2026-12-03T09:10:00', status: 'PROCESSING' },
  { id: 201, fileName: 'TCP_흐름제어_정리.pdf', groupName: '네트워크 기초', uploadedAt: '2026-12-01T20:05:00', status: 'DONE' },
  { id: 202, fileName: 'HTTP_강의자료_스캔본.pdf', groupName: '네트워크 기초', uploadedAt: '2026-11-30T11:42:00', status: 'FAILED' },
  { id: 301, fileName: '그래프_탐색_BFS_DFS.pdf', groupName: '알고리즘 주 2회', uploadedAt: '2026-11-29T16:20:00', status: 'DONE' },
]

export const mockRecentQuestions: RecentQuestion[] = [
  { documentId: 101, documentName: '03_프로세스와_스레드.pdf', question: '컨텍스트 스위칭 비용이 스레드에서 더 작은 이유는?' },
  { documentId: 201, documentName: 'TCP_흐름제어_정리.pdf', question: '슬라이딩 윈도우 크기는 누가 정하나요?' },
  { documentId: 101, documentName: '03_프로세스와_스레드.pdf', question: '멀티프로세스와 멀티스레드 장단점 비교해줘' },
  { documentId: 301, documentName: '그래프_탐색_BFS_DFS.pdf', question: '최단 경로 문제에 BFS를 쓰는 조건은?' },
  { documentId: 201, documentName: 'TCP_흐름제어_정리.pdf', question: '흐름 제어와 혼잡 제어의 차이' },
]
