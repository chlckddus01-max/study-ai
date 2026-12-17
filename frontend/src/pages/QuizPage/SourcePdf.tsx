import { apiUrl } from '../../api/config'
import PdfViewer from '../DocumentDetailPage/PdfViewer'
import styles from './SourcePdf.module.css'

type SourcePdfProps = {
  documentId: number
  documentName: string
  sourcePage: number // 힌트가 알려 준 근거 페이지 (머리말에 표시)
  page: number // 지금 보고 있는 페이지 (앞뒤로 넘겨 볼 수 있어 근거 페이지와 다를 수 있다)
  onPageChange: (page: number) => void
  highlightKey: number // 바뀔 때마다 페이지를 한 번 깜박여 표시
  onClose: () => void
}

// 퀴즈 화면에서 근거 페이지를 보여 주는 "머리말 + PDF 뷰어".
// 넓은 화면은 왼쪽 칸(QuizPage), 폰·태블릿은 아래에서 올라오는 창(PdfSheet) 안에 같은 것을 넣는다.
// 문서 화면의 PdfViewer를 그대로 다시 쓴다
function SourcePdf({ documentId, documentName, sourcePage, page, onPageChange, highlightKey, onClose }: SourcePdfProps) {
  return (
    <div className={styles.wrap}>
      <header className={styles.header}>
        <p className={styles.title}>
          <span className={styles.docName}>{documentName}</span>
          <span className={styles.pageLabel}>근거 {sourcePage}쪽</span>
        </p>
        <button type="button" className={styles.close} onClick={onClose} aria-label="PDF 닫기">
          ×
        </button>
      </header>
      <div className={styles.body}>
        <PdfViewer
          fileUrl={apiUrl(`/api/documents/${documentId}/file`)}
          page={page}
          onPageChange={onPageChange}
          highlightKey={highlightKey}
        />
      </div>
    </div>
  )
}

export default SourcePdf
