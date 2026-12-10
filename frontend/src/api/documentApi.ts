// 문서 상세 + 채팅 화면(SCR-002)이 쓰는 함수.
// 문서 정보·PDF·채팅 답변은 진짜 백엔드 API, 이전 대화와 그룹 이름은 아직 목업이다.
import { apiFetch, toApiError } from './client'
import { apiUrl } from './config'
import { mockChatHistory } from '../mocks/chatData'
import { mockGroups } from '../mocks/mainData'
import type { ChatMessage, DocumentDetail, DocumentSummary } from '../types/api'

function mockResponse<T>(data: T): Promise<T> {
  return new Promise((resolve) => setTimeout(() => resolve(data), 200))
}

// 백엔드 상세 응답 중 이 화면에 필요한 부분 (backend의 DocumentDetailResponse.java)
// 응답에는 pages(페이지별 텍스트)도 들어 있지만 지금 화면에서는 쓰지 않아서 적지 않았다.
type DocumentDetailResponse = {
  id: number
  fileName: string
  pageCount: number | null
  groupId: number
}

// GET /api/documents/:documentId — 문서가 속한 그룹의 멤버만
// 실패하면 ApiError를 던진다: 403(그룹 멤버 아님) / 404(없는 문서) / 0(서버 연결 실패) → 화면이 status로 문구를 고른다
export async function fetchDocument(documentId: number): Promise<DocumentDetail> {
  const res = await apiFetch(`/api/documents/${documentId}`)
  if (!res.ok) throw await toApiError(res, '문서를 불러오지 못했어요.')
  const doc: DocumentDetailResponse = await res.json()
  return {
    id: doc.id,
    fileName: doc.fileName,
    groupId: doc.groupId,
    // 그룹 API가 아직 없어서 이름은 목업 그룹 목록에서 찾는다
    groupName: mockGroups.find((g) => g.id === doc.groupId)?.name ?? '',
    pageCount: doc.pageCount ?? 0,
    // 원본 PDF를 내려주는 주소. PDF 뷰어(react-pdf)가 이 주소로 파일을 읽는다 (토큰 헤더는 PdfViewer가 붙인다)
    fileUrl: apiUrl(`/api/documents/${documentId}/file`),
  }
}

// POST /api/documents/:documentId/summary
// 처음에는 서버가 AI로 요약을 만들어서(수 초~1분) 저장하고, 다음부터는 저장된 요약을 바로 돌려준다.
// 실패(503 AI 오류, 400 추출 전 문서 등)하면 서버가 준 message로 Error를 던진다 → 부르는 쪽에서 catch
export async function createSummary(documentId: number): Promise<DocumentSummary> {
  const res = await apiFetch(`/api/documents/${documentId}/summary`, { method: 'POST' })
  if (!res.ok) throw await toApiError(res, '요약을 만들지 못했어요. 잠시 후 다시 시도해 주세요.')
  return res.json()
}

// 백엔드가 생기면 예: GET /api/documents/:documentId/chat
// 대화 저장 기능이 아직 없어서, 실제로 올린 문서는 빈 대화로 시작한다 (목업 문서만 예시 대화)
export function fetchChatHistory(documentId: number): Promise<ChatMessage[]> {
  return mockResponse(mockChatHistory[documentId] ?? [])
}

// 질문을 보내고 답변을 "한 글자씩" 받는다.
// onToken: 글자가 하나 도착할 때마다 호출되는 함수 (화면에 이어 붙이는 일은 부르는 쪽이 한다)
// 반환값: 답변이 끝나면 출처 페이지 번호를 돌려주는 Promise
//
// POST /api/documents/:documentId/chat 의 SSE 스트림을 읽는다. 서버는 이런 글을 조금씩 보낸다:
//
//   event:token            ← 답변 조각 (여러 번)
//   data: {"text":"안녕"}
//                          ← 빈 줄 = 이벤트 하나 끝
//   event:done             ← 끝. 출처 페이지 번호 (문서에서 근거를 못 찾았으면 [])
//   data: {"sources":[3,5]}
//
//   event:error            ← 실패. message는 화면에 그대로 보여 줄 수 있는 문장
//   data: {"message":"이 문서는 아직 질문 준비(임베딩)가 안 됐어요"}
//
// 이 함수는 절대 실패(reject)하지 않는다. 실패하면 ChatPanel의 `await`에서 멈춰 입력 잠금이 안 풀리기 때문.
// 대신 에러 문구를 onToken으로 채팅에 보여 주고 빈 출처([])로 끝낸다.
const CHAT_ERROR_MESSAGE = '답변을 가져오지 못했어요. 다시 시도해 주세요.'

export async function askQuestion(
  documentId: number,
  question: string,
  onToken: (token: string) => void,
): Promise<number[]> {
  let receivedText = false // 답변 조각을 하나라도 받았는지 (에러 문구 앞에 줄바꿈을 넣을지 결정)

  // message: 서버가 알려 준 이유. 없으면(네트워크 오류 등) 기본 문구
  function showError(message: string = CHAT_ERROR_MESSAGE) {
    onToken((receivedText ? '\n\n' : '') + message)
  }

  try {
    // apiFetch: 로그인 토큰을 붙인다. SSE도 일반 요청이라 헤더를 똑같이 붙일 수 있다
    // (브라우저 기본 EventSource는 헤더를 못 붙이고 GET만 돼서 fetch로 직접 읽는다)
    const response = await apiFetch(`/api/documents/${documentId}/chat`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
      body: JSON.stringify({ question }),
    })
    // 4xx/5xx(서버 에러, 백엔드가 꺼져 있으면 Vite 프록시가 502) → 에러. 403처럼 이유가 있으면 그 문구를
    if (!response.ok || !response.body) {
      showError((await toApiError(response, CHAT_ERROR_MESSAGE)).message)
      return []
    }

    // response.body는 "스트림": 전체가 다 오기 전에 도착한 만큼씩 꺼내 읽을 수 있다.
    // reader.read()를 부를 때마다 새로 도착한 바이트 덩어리(Uint8Array)를 하나 준다.
    const reader = response.body.getReader()
    // 바이트 → 글자. stream: true는 "한글처럼 여러 바이트인 글자가 덩어리 경계에서 잘려도 다음 덩어리와 이어 붙여라"
    const decoder = new TextDecoder()
    let buffer = '' // 아직 빈 줄(이벤트 끝)을 못 만난 글자들을 모아 두는 곳

    while (true) {
      const { done, value } = await reader.read()
      if (done) break // 서버가 연결을 닫음
      buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')

      // 빈 줄("\n\n")이 나올 때마다 이벤트 하나가 완성된 것. 완성된 것만 꺼내고 나머지는 buffer에 남긴다.
      let end = buffer.indexOf('\n\n')
      while (end !== -1) {
        const rawEvent = buffer.slice(0, end)
        buffer = buffer.slice(end + 2)
        end = buffer.indexOf('\n\n')

        // "event:token\ndata: {...}" → 이름과 데이터로 나누기
        let eventName = 'message'
        let data = ''
        for (const line of rawEvent.split('\n')) {
          if (line.startsWith('event:')) eventName = line.slice(6).trim()
          else if (line.startsWith('data:')) data += line.slice(5).trim()
        }
        if (!data) continue

        const payload = JSON.parse(data)
        if (eventName === 'token') {
          receivedText = true
          onToken(payload.text) // 화면에 이어 붙이기 (ChatPanel이 넘겨준 함수)
        } else if (eventName === 'done') {
          await reader.cancel() // 더 읽을 필요 없음
          return payload.sources ?? []
        } else if (eventName === 'error') {
          showError(payload.message ?? CHAT_ERROR_MESSAGE)
          return []
        }
      }
    }

    // done 이벤트 없이 연결이 끊김 (서버 중단, 네트워크 끊김)
    showError()
    return []
  } catch {
    // fetch 자체 실패(네트워크 오류)나 JSON 파싱 실패
    showError()
    return []
  }
}
