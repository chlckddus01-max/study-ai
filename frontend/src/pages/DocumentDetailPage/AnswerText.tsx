import Markdown from 'react-markdown'
import type { Components } from 'react-markdown'
import remarkBreaks from 'remark-breaks'
import { PAGE_LINK_PREFIX, prepareAnswer } from './citations'
import styles from './AnswerText.module.css'

type AnswerTextProps = {
  text: string
  isStreaming: boolean // 아직 글자가 오는 중이면 true (끝에 깜박이는 커서)
  onSourceClick: (page: number) => void // 본문 속 쪽 칩을 눌렀을 때
}

// 화면에 그려도 되는 마크다운 요소: 문단·굵게·기울임·목록·줄바꿈 (+ 쪽 칩용 링크, 제목은 굵은 문단으로)
// 그 밖의 요소(표·코드·이미지·인용문 등)는 태그를 버리고 안의 글자만 남긴다 (unwrapDisallowed)
const ALLOWED = ['p', 'strong', 'em', 'ul', 'ol', 'li', 'br', 'a', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6']

// AI 답변 본문. react-markdown이 마크다운 글(**굵게**, - 목록)을 React 요소로 바꿔 그린다.
// 글자를 HTML로 직접 끼워 넣지 않으므로(dangerouslySetInnerHTML을 쓰지 않음) 답변에 <script> 같은 게 섞여도 실행되지 않는다.
// skipHtml: 답변 속 HTML 태그는 아예 무시한다
function AnswerText({ text, isStreaming, onSourceClick }: AnswerTextProps) {
  // 아직 첫 글자도 안 왔으면 커서만
  if (text === '') {
    return <span className={styles.cursorOnly} aria-label="답변을 쓰는 중" />
  }

  // 마크다운 요소마다 "어떻게 그릴지"를 바꾼다
  const components: Components = {
    // 링크: 쪽 칩(#page-3)만 버튼으로, 다른 링크는 글자만 (AI가 만든 바깥 주소로 이동하지 않게)
    a: ({ href, children }) => {
      if (href?.startsWith(PAGE_LINK_PREFIX)) {
        const page = Number(href.slice(PAGE_LINK_PREFIX.length))
        return (
          <button type="button" className={styles.pageChip} onClick={() => onSourceClick(page)}>
            {children}
          </button>
        )
      }
      return <span>{children}</span>
    },
    // 제목(#)은 답변 안에서 너무 커 보이므로 굵은 문단으로
    h1: ({ children }) => <p className={styles.heading}>{children}</p>,
    h2: ({ children }) => <p className={styles.heading}>{children}</p>,
    h3: ({ children }) => <p className={styles.heading}>{children}</p>,
    h4: ({ children }) => <p className={styles.heading}>{children}</p>,
    h5: ({ children }) => <p className={styles.heading}>{children}</p>,
    h6: ({ children }) => <p className={styles.heading}>{children}</p>,
  }

  return (
    // streaming 클래스: 마지막 글자 뒤에 깜박이는 커서를 CSS로 붙인다
    <div className={isStreaming ? `${styles.answer} ${styles.streaming}` : styles.answer}>
      <Markdown
        remarkPlugins={[remarkBreaks]} // 줄바꿈 한 번(엔터)도 화면에서 줄바꿈으로
        allowedElements={ALLOWED}
        unwrapDisallowed
        skipHtml
        components={components}
      >
        {prepareAnswer(text, isStreaming)}
      </Markdown>
    </div>
  )
}

export default AnswerText
