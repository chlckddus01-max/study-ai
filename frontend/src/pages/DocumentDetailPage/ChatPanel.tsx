import { useEffect, useRef, useState } from 'react'
import type { KeyboardEvent } from 'react'
import { askQuestion, fetchChatHistory } from '../../api/documentApi'
import type { ChatMessage } from '../../types/api'
import AnswerText from './AnswerText'
import styles from './ChatPanel.module.css'

type ChatPanelProps = {
  documentId: number
  // 출처 칩을 눌렀을 때 부르는 함수. 실제로 PDF를 넘기는 일은 부모가 한다 (ChatPanel은 PDF를 모른다)
  onSourceClick: (page: number) => void
}

// 오른쪽 채팅 영역: 메시지 목록 + 입력창
function ChatPanel({ documentId, onSourceClick }: ChatPanelProps) {
  // 화면에 보이는 대화 전체. 이 배열이 바뀌면 React가 목록을 다시 그린다.
  const [messages, setMessages] = useState<ChatMessage[]>([])
  // 입력창에 지금 써 있는 글자
  const [input, setInput] = useState('')
  // 답변이 나오는 중인지. true인 동안 입력을 잠근다.
  const [isAnswering, setIsAnswering] = useState(false)
  // 이전 대화를 받아 왔는지. 받기 전에는 "물어보세요" 안내를 띄우지 않는다 (기록이 있는데 잠깐 비어 보이지 않게)
  const [isHistoryLoaded, setIsHistoryLoaded] = useState(false)

  // useRef: 화면을 다시 그리지 않고 값을 담아 두는 상자. 여기서는 목록 맨 아래 요소를 가리킨다.
  const bottomRef = useRef<HTMLDivElement>(null)

  // 처음(그리고 문서가 바뀔 때) 서버에 저장된 이전 대화를 불러온다
  useEffect(() => {
    let ignore = false
    fetchChatHistory(documentId)
      .then((history) => {
        if (!ignore) setMessages(history)
      })
      .catch(() => {
        // 기록을 못 불러와도 새 질문은 할 수 있게 빈 대화로 둔다 (403이면 화면 전체가 이미 "접근 권한 없음")
      })
      .finally(() => {
        if (!ignore) setIsHistoryLoaded(true)
      })
    return () => {
      ignore = true
    }
  }, [documentId])

  // 메시지가 바뀔 때마다(글자가 하나 붙을 때도) 맨 아래로 스크롤
  useEffect(() => {
    bottomRef.current?.scrollIntoView({ block: 'end' })
  }, [messages])

  async function send() {
    const question = input.trim()
    if (!question || isAnswering) return

    const userId = Date.now()
    const answerId = userId + 1

    // ① 내 질문 + 비어 있는 AI 답변을 목록 끝에 추가 (기존 배열을 고치지 않고 새 배열을 만든다)
    setMessages((prev) => [
      ...prev,
      { id: userId, role: 'user', text: question },
      { id: answerId, role: 'assistant', text: '' },
    ])
    setInput('')
    setIsAnswering(true)

    // ② 글자가 하나 올 때마다 그 AI 답변의 text 뒤에 이어 붙인다
    const sources = await askQuestion(documentId, question, (token) => {
      setMessages((prev) =>
        prev.map((m) => (m.id === answerId ? { ...m, text: m.text + token } : m)),
      )
    })

    // ③ 다 끝나면 출처를 붙이고 잠금 해제
    setMessages((prev) => prev.map((m) => (m.id === answerId ? { ...m, sources } : m)))
    setIsAnswering(false)
  }

  function handleKeyDown(e: KeyboardEvent<HTMLTextAreaElement>) {
    // isComposing: 한글을 조합하는 중(예: "ㅎ"→"하"→"한")에 누른 Enter는 글자 확정용이므로 무시
    if (e.nativeEvent.isComposing) return
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault() // 기본 동작(줄바꿈)을 막고
      send() // 보내기
    }
    // Shift+Enter는 아무것도 안 함 → textarea 기본 동작대로 줄바꿈
  }

  return (
    <section className={styles.chat}>
      <div className={styles.messages}>
        {/* 아직 대화가 없을 때 안내 */}
        {isHistoryLoaded && messages.length === 0 && (
          <p className={styles.empty}>
            이 문서에 대해 궁금한 점을 물어보세요.
            <br />
            답변에는 근거가 된 페이지가 함께 표시돼요.
          </p>
        )}
        {messages.map((m, index) =>
          m.role === 'user' ? (
            <div key={m.id} className={styles.userBubble}>
              {m.text}
            </div>
          ) : (
            <div key={m.id} className={styles.answer}>
              <p className={styles.aiName}>
                study<span className={styles.aiDot}>·</span>ai
              </p>
              {/* 마크다운으로 그린다. 마지막 메시지가 아직 나오는 중이면 끝에 깜박이는 커서 */}
              <AnswerText
                text={m.text}
                isStreaming={isAnswering && index === messages.length - 1}
                onSourceClick={onSourceClick}
              />
              {m.sources && m.sources.length > 0 && (
                <div className={styles.sources}>
                  {m.sources.map((page) => (
                    // 출처 칩: 누르면 부모에게 "N쪽 눌림"을 알린다 → PDF가 그 쪽으로 이동
                    <button
                      key={page}
                      type="button"
                      className={styles.sourceChip}
                      onClick={() => onSourceClick(page)}
                    >
                      {page}쪽
                    </button>
                  ))}
                </div>
              )}
            </div>
          ),
        )}
        <div ref={bottomRef} />
      </div>

      <div className={styles.inputArea}>
        <div className={styles.inputBox}>
          <textarea
            className={styles.textarea}
            // value + onChange: 입력창 글자를 state와 묶는다 ("제어 컴포넌트")
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={handleKeyDown}
            placeholder={isAnswering ? '답변을 쓰는 중이에요…' : '이 문서에 대해 질문해 보세요'}
            disabled={isAnswering}
            rows={2}
          />
          <button
            type="button"
            className={styles.sendButton}
            onClick={send}
            disabled={isAnswering || input.trim() === ''}
          >
            보내기
          </button>
        </div>
        <p className={styles.hint}>Enter 보내기 · Shift+Enter 줄바꿈</p>
      </div>
    </section>
  )
}

export default ChatPanel
