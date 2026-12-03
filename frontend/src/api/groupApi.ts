// 그룹 문서 화면(SCR-001)이 쓰는 데이터 가져오기 함수.
// 문서 목록과 업로드는 진짜 백엔드 API를 부르고, 그룹 정보는 아직 목업이다.
import { apiUrl } from './config'
import { mockGroups } from '../mocks/mainData'
import type { DocumentStatus, Group, GroupDocument } from '../types/api'

function mockResponse<T>(data: T): Promise<T> {
  return new Promise((resolve) => setTimeout(() => resolve(data), 200))
}

// 백엔드가 생기면 예: GET /api/groups/:groupId
// 없는 그룹이면 null
export function fetchGroup(groupId: number): Promise<Group | null> {
  return mockResponse(mockGroups.find((g) => g.id === groupId) ?? null)
}

// 백엔드가 실제로 보내는 문서 모양 (backend의 DocumentResponse.java와 같다)
// 화면용 타입(GroupDocument)과 조금 달라서, 아래 toGroupDocument에서 바꿔 준다.
type DocumentResponse = {
  id: number
  fileName: string
  status: DocumentStatus
  pageCount: number | null // 추출 전에는 null
  uploadedAt: string
  userId: number
  groupId: number
  errorMessage: string | null
}

// 백엔드 응답 → 화면에서 쓰는 모양
function toGroupDocument(doc: DocumentResponse): GroupDocument {
  return {
    id: doc.id,
    fileName: doc.fileName,
    uploaderName: `사용자 ${doc.userId}`, // 로그인/회원 기능이 생기면 실제 이름으로
    uploadedAt: doc.uploadedAt,
    pageCount: doc.pageCount ?? 0,
    status: doc.status,
    errorMessage: doc.errorMessage ?? undefined, // null → undefined (화면 타입은 "없으면 undefined")
  }
}

// GET /api/documents
// 지금은 그룹 구분 없이 전체 목록이다. (백엔드가 모든 문서를 groupId=1로 저장하는 단계)
// _groupId: 앞에 _를 붙이면 "아직 안 쓰는 매개변수"라는 뜻으로, TypeScript가 경고하지 않는다.
export async function fetchGroupDocuments(_groupId: number): Promise<GroupDocument[]> {
  const res = await fetch(apiUrl('/api/documents'))
  if (!res.ok) throw new Error(`문서 목록을 불러오지 못했어요 (${res.status})`)
  const docs: DocumentResponse[] = await res.json()
  return docs.map(toGroupDocument)
}

// POST /api/documents (multipart/form-data, 필드 이름 "file")
// 서버가 텍스트 추출까지 끝낸 뒤 DONE 또는 FAILED 상태의 문서를 돌려준다.
// 실패(400 PDF 아님, 413 10MB 초과 등)하면 서버가 준 message로 Error를 던진다 → 부르는 쪽에서 catch
export async function uploadDocument(file: File): Promise<GroupDocument> {
  // FormData: 파일을 "폼으로 보내기" 형식으로 담는 상자.
  // Content-Type 헤더는 직접 쓰지 않는다. 브라우저가 파일 경계(boundary) 정보까지 넣어 자동으로 채운다.
  const form = new FormData()
  form.append('file', file)

  const res = await fetch(apiUrl('/api/documents'), { method: 'POST', body: form })
  if (!res.ok) {
    // 에러 응답 본문 {"message": "..."}에서 문구를 꺼낸다. JSON이 아니면(예: 프록시 502) 기본 문구
    const body = await res.json().catch(() => null)
    throw new Error(body?.message ?? '업로드에 실패했어요. 다시 시도해 주세요.')
  }
  return toGroupDocument(await res.json())
}
