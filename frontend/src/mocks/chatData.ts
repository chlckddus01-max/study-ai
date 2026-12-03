// 문서 상세 + 채팅 화면(SCR-002)용 목업 대화. key는 문서 id.
import type { ChatMessage } from '../types/api'

export const mockChatHistory: Record<number, ChatMessage[]> = {
  101: [
    { id: 1, role: 'user', text: '멀티프로세스와 멀티스레드 장단점 비교해줘' },
    {
      id: 2,
      role: 'assistant',
      text: '멀티프로세스는 프로세스마다 메모리가 따로라서 하나가 죽어도 다른 프로세스에 영향이 적지만, 메모리를 많이 쓰고 프로세스 사이 통신(IPC)이 번거로워요.\n\n멀티스레드는 한 프로세스 안에서 메모리(코드·데이터·힙)를 공유해서 가볍고 통신이 쉽지만, 공유 자원을 동시에 건드리면 동기화 문제가 생기고 스레드 하나의 오류가 프로세스 전체를 멈출 수 있어요.',
      sources: [12, 14],
    },
    { id: 3, role: 'user', text: '컨텍스트 스위칭 비용이 스레드에서 더 작은 이유는?' },
    {
      id: 4,
      role: 'assistant',
      text: '같은 프로세스의 스레드끼리는 주소 공간을 공유하기 때문이에요. 프로세스를 바꿀 때는 메모리 매핑(페이지 테이블)을 바꾸고 TLB도 비워야 하지만, 스레드 전환은 레지스터와 스택 포인터 정도만 바꾸면 돼요.',
      sources: [18],
    },
  ],
}

// 목업 대화가 따로 없는 문서에 보여 줄 기본 대화
export const defaultChatHistory: ChatMessage[] = [
  { id: 1, role: 'user', text: '이 문서 핵심만 세 줄로 정리해줘' },
  {
    id: 2,
    role: 'assistant',
    text: '1. 이 장에서 다루는 핵심 개념과 정의\n2. 개념이 실제로 쓰이는 예시\n3. 시험에 자주 나오는 비교 포인트\n\n(목업 답변이에요. AI가 연결되면 실제 문서 내용으로 정리해요.)',
    sources: [1, 3],
  },
  { id: 3, role: 'user', text: '처음 공부할 때 어디부터 보면 좋아?' },
  {
    id: 4,
    role: 'assistant',
    text: '앞부분의 개요와 용어 정리부터 읽고, 그다음 예시 그림이 있는 쪽을 보는 걸 추천해요.',
    sources: [2],
  },
]
