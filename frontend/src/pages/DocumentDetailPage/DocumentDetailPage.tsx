import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { fetchDocument } from '../../api/documentApi'
import type { DocumentDetail } from '../../types/api'
import ChatPanel from './ChatPanel'
import PdfViewer from './PdfViewer'
import styles from './DocumentDetailPage.module.css'

// SCR-002 문서 상세 + 채팅 (DESIGN.md 6절, 경로 /documents/:documentId)
// 왼쪽 메뉴 없이 상단 바 + 왼쪽 PDF 뷰어 + 오른쪽 채팅.
// PdfViewer와 ChatPanel은 형제라서 서로 직접 말을 못 한다 → 둘이 함께 쓰는 값(지금 페이지)은 부모인 여기서 들고 있는다.
function DocumentDetailPage() {
  const { documentId } = useParams()
  const id = Number(documentId)

  const [doc, setDoc] = useState<DocumentDetail | null>(null)
  const [notFound, setNotFound] = useState(false)

  // ── 끌어올린 state ──
  // PDF가 지금 보여 주는 페이지. PdfViewer(보여 주기)와 ChatPanel(출처 클릭으로 바꾸기)이 함께 쓴다.
  const [page, setPage] = useState(1)
  // 출처를 누른 횟수. 바뀔 때마다 PdfViewer가 형광펜 표시를 한 번 깜박인다.
  // (같은 12쪽 칩을 두 번 눌러도 page는 그대로 12라서, 다시 깜박이게 하려면 별도 숫자가 필요하다)
  const [highlightKey, setHighlightKey] = useState(0)

  // ChatPanel에 넘겨줄 함수: "출처 N쪽이 눌렸다"는 신호를 받아 부모의 state를 바꾼다
  function handleSourceClick(sourcePage: number) {
    setPage(sourcePage)
    setHighlightKey((k) => k + 1)
  }

  useEffect(() => {
    let ignore = false
    fetchDocument(id).then((d) => {
      if (ignore) return
      if (d) setDoc(d)
      else setNotFound(true)
    })
    return () => {
      ignore = true
    }
  }, [id])

  if (notFound) {
    return (
      <div className={styles.notFound}>
        <p>문서를 찾을 수 없어요.</p>
        <Link to="/" className={styles.homeLink}>
          ← 메인으로
        </Link>
      </div>
    )
  }

  return (
    <div className={styles.page}>
      {/* 1. 상단 바 */}
      <header className={styles.topBar}>
        {/* 데이터가 오기 전에는 doc이 null → 뒤로가기는 메인으로 */}
        <Link to={doc ? `/groups/${doc.groupId}/documents` : '/'} className={styles.back}>
          ← {doc?.groupName}
        </Link>
        <h1 className={styles.docTitle}>{doc?.fileName}</h1>
        <div className={styles.actions}>
          {/* disabled: 눌리지 않는 버튼. 요약·퀴즈 기능이 생기면 풀어 준다 */}
          <button type="button" className={styles.actionButton} disabled title="준비 중">
            요약 보기
          </button>
          <button type="button" className={styles.actionButton} disabled title="준비 중">
            퀴즈 만들기
          </button>
        </div>
      </header>

      <div className={styles.body}>
        {/* 2. PDF 뷰어: 부모의 page를 받아서 보여 주고, ‹ › 버튼을 누르면 setPage로 부모 값을 바꾼다 */}
        {doc ? (
          <PdfViewer
            fileUrl={doc.fileUrl}
            page={page}
            onPageChange={setPage}
            highlightKey={highlightKey}
          />
        ) : (
          <div />
        )}

        {/* 3. 채팅: 출처 칩을 누르면 handleSourceClick이 불려 부모의 page가 바뀐다 → PdfViewer가 다시 그려진다 */}
        <ChatPanel documentId={id} onSourceClick={handleSourceClick} />
      </div>
    </div>
  )
}

export default DocumentDetailPage
