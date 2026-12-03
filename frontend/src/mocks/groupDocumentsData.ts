// 그룹 문서 화면(SCR-001)용 목업. key는 그룹 id.
// id와 파일명은 mainData.ts의 최근 문서와 맞춰 두었다 (메인에서 본 문서가 여기에도 보이도록).
import type { GroupDocument } from '../types/api'

export const mockGroupDocuments: Record<number, GroupDocument[]> = {
  1: [
    { id: 102, uploaderName: '김민준', fileName: '04_CPU_스케줄링.pdf', uploadedAt: '2026-12-03T09:10:00', pageCount: 38, status: 'PROCESSING', progress: 62 },
    { id: 101, uploaderName: '이서연', fileName: '03_프로세스와_스레드.pdf', uploadedAt: '2026-12-02T14:30:00', pageCount: 42, status: 'DONE' },
    { id: 103, uploaderName: '김민준', fileName: '02_운영체제_구조.pdf', uploadedAt: '2026-11-27T19:00:00', pageCount: 31, status: 'DONE' },
    { id: 104, uploaderName: '박지호', fileName: '01_운영체제_개요.pdf', uploadedAt: '2026-11-25T19:05:00', pageCount: 24, status: 'DONE' },
  ],
  2: [
    { id: 201, uploaderName: '최유나', fileName: 'TCP_흐름제어_정리.pdf', uploadedAt: '2026-12-01T20:05:00', pageCount: 18, status: 'DONE' },
    { id: 202, uploaderName: '정하늘', fileName: 'HTTP_강의자료_스캔본.pdf', uploadedAt: '2026-11-30T11:42:00', pageCount: 56, status: 'FAILED', errorMessage: '스캔 이미지라 글자를 읽지 못했어요' },
    { id: 203, uploaderName: '최유나', fileName: 'OSI_7계층.pdf', uploadedAt: '2026-11-28T10:15:00', pageCount: 12, status: 'PROCESSING', progress: 15 },
  ],
  3: [
    { id: 301, uploaderName: '한도윤', fileName: '그래프_탐색_BFS_DFS.pdf', uploadedAt: '2026-11-29T16:20:00', pageCount: 27, status: 'DONE' },
  ],
}
