// 그룹과 그룹 문서 화면(SCR-001)이 쓰는 API 함수.
// 모든 요청은 apiFetch / apiJson을 거쳐 로그인 토큰이 붙는다 (api/client.ts)
import { apiFetch, apiJson, toApiError } from './client'
import type { DocumentStatus, Group, GroupDetail, GroupDocument } from '../types/api'

// ── 그룹 ──

// GET /api/groups/me — 내가 속한 그룹 목록 (멤버 수, 문서 수 포함)
export function fetchMyGroups(): Promise<Group[]> {
  return apiJson<Group[]>('/api/groups/me', { fallback: '그룹 목록을 불러오지 못했어요.' })
}

// GET /api/groups/:groupId — 그룹 상세 (초대 코드, 멤버 목록). 멤버가 아니면 403 → ApiError
export function fetchGroup(groupId: number): Promise<GroupDetail> {
  return apiJson<GroupDetail>(`/api/groups/${groupId}`, { fallback: '그룹을 불러오지 못했어요.' })
}

// POST /api/groups — 그룹 만들기. 만든 사람은 OWNER가 되고 응답에 초대 코드가 들어 있다
export function createGroup(name: string, description: string): Promise<GroupDetail> {
  return apiJson<GroupDetail>('/api/groups', {
    method: 'POST',
    body: { name, description },
    fallback: '그룹을 만들지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}

// POST /api/groups/join — 초대 코드로 참여. 이미 멤버여도 성공, 없는 코드면 404
export function joinGroup(inviteCode: string): Promise<GroupDetail> {
  return apiJson<GroupDetail>('/api/groups/join', {
    method: 'POST',
    body: { inviteCode },
    fallback: '그룹에 참여하지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}

// ── 그룹 관리 ──
// 실패하면 서버 문구로 ApiError를 던진다. 예: 방장이 나가려 하면 409 "방장을 다른 멤버에게 넘긴 뒤 나갈 수 있어요"

// DELETE /api/groups/:groupId/members/me — 그룹 나가기. 성공하면 204(본문 없음)라 apiJson 대신 apiFetch를 쓴다
export async function leaveGroup(groupId: number): Promise<void> {
  const res = await apiFetch(`/api/groups/${groupId}/members/me`, { method: 'DELETE' })
  if (!res.ok) throw await toApiError(res, '그룹에서 나가지 못했어요. 잠시 후 다시 시도해 주세요.')
}

// POST /api/groups/:groupId/owner — 방장 넘기기 (방장만). 바뀐 그룹 상세(내 역할은 MEMBER)가 온다
export function transferOwner(groupId: number, userId: number): Promise<GroupDetail> {
  return apiJson<GroupDetail>(`/api/groups/${groupId}/owner`, {
    method: 'POST',
    body: { userId },
    fallback: '방장을 넘기지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}

// DELETE /api/groups/:groupId/members/:userId — 멤버 내보내기 (방장만).
// 내보낸 사람이 예전 코드로 다시 들어오지 못하게 서버가 초대 코드도 새로 바꾼다 → 응답의 inviteCode가 새 코드
export function removeMember(groupId: number, userId: number): Promise<GroupDetail> {
  return apiJson<GroupDetail>(`/api/groups/${groupId}/members/${userId}`, {
    method: 'DELETE',
    fallback: '멤버를 내보내지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}

// POST /api/groups/:groupId/invite-code — 초대 코드 재발급 (방장만). 이전 코드는 바로 쓸 수 없게 된다
export function reissueInviteCode(groupId: number): Promise<GroupDetail> {
  return apiJson<GroupDetail>(`/api/groups/${groupId}/invite-code`, {
    method: 'POST',
    fallback: '초대 코드를 바꾸지 못했어요. 잠시 후 다시 시도해 주세요.',
  })
}

// DELETE /api/groups/:groupId — 그룹 삭제 (방장만). 실수를 막으려고 그룹 이름을 body로 함께 보낸다 (다르면 400)
export async function deleteGroup(groupId: number, name: string): Promise<void> {
  const res = await apiFetch(`/api/groups/${groupId}`, {
    method: 'DELETE',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name }),
  })
  if (!res.ok) throw await toApiError(res, '그룹을 삭제하지 못했어요. 잠시 후 다시 시도해 주세요.')
}

// ── 그룹 문서 ──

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
  progress: number | null // 처리 진행률 0~100 (PROCESSING일 때만 의미 있음)
  uploaderNickname: string | null // 올린 사람 닉네임 (목록·업로드 응답에만 들어 있다)
}

// 백엔드 응답 → 화면에서 쓰는 모양
function toGroupDocument(doc: DocumentResponse): GroupDocument {
  return {
    id: doc.id,
    fileName: doc.fileName,
    uploaderName: doc.uploaderNickname ?? '',
    uploadedAt: doc.uploadedAt,
    pageCount: doc.pageCount ?? 0,
    status: doc.status,
    errorMessage: doc.errorMessage ?? undefined, // null → undefined (화면 타입은 "없으면 undefined")
    progress: doc.progress ?? undefined,
  }
}

// GET /api/groups/:groupId/documents — 그룹 멤버만 (아니면 403)
export async function fetchGroupDocuments(groupId: number): Promise<GroupDocument[]> {
  const res = await apiFetch(`/api/groups/${groupId}/documents`)
  if (!res.ok) throw await toApiError(res, '문서 목록을 불러오지 못했어요.')
  const docs: DocumentResponse[] = await res.json()
  return docs.map(toGroupDocument)
}

// POST /api/groups/:groupId/documents (multipart/form-data, 필드 이름 "file")
// 서버는 텍스트 추출까지만 하고 바로 응답한다. 보통 PROCESSING(진행률 10%) 상태로 오고,
// 임베딩(질문 준비)은 서버가 뒤에서 계속한다 → 목록을 다시 불러오면 진행률이 올라가 있다. 읽을 수 없는 PDF면 바로 FAILED.
// 실패(400 PDF 아님, 413 10MB 초과 등)하면 서버가 준 message로 Error를 던진다 → 부르는 쪽에서 catch
export async function uploadDocument(groupId: number, file: File): Promise<GroupDocument> {
  // FormData: 파일을 "폼으로 보내기" 형식으로 담는 상자.
  // Content-Type 헤더는 직접 쓰지 않는다. 브라우저가 파일 경계(boundary) 정보까지 넣어 자동으로 채운다.
  const form = new FormData()
  form.append('file', file)

  const res = await apiFetch(`/api/groups/${groupId}/documents`, { method: 'POST', body: form })
  // 에러 응답 본문 {"message": "..."}의 문구로 Error를 던진다. JSON이 아니면(예: 프록시 502) 기본 문구
  if (!res.ok) throw await toApiError(res, '업로드에 실패했어요. 다시 시도해 주세요.')
  return toGroupDocument(await res.json())
}

// POST /api/documents/:documentId/embeddings — "다시 시도" 버튼
// 임베딩(질문 준비)에 실패한 문서를 서버가 다시 처리하게 한다. 바로 PROCESSING 상태의 문서가 온다.
export async function retryDocument(documentId: number): Promise<GroupDocument> {
  const res = await apiFetch(`/api/documents/${documentId}/embeddings`, { method: 'POST' })
  if (!res.ok) throw await toApiError(res, '다시 시도하지 못했어요. 잠시 후 다시 시도해 주세요.')
  return toGroupDocument(await res.json())
}
