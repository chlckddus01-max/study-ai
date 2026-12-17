import { useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import { apiUrl } from '../../api/config'
import PdfViewer from '../DocumentDetailPage/PdfViewer'
import styles from './PdfSheet.module.css'

type PdfSheetProps = {
  documentId: number
  documentName: string
  page: number // 처음 열 페이지 (근거 페이지)
  onClose: () => void
}

// 폰에서 "PDF ○쪽 다시 보기"를 누르면 화면 아래에서 올라오는 창 (바텀 시트).
// 새 탭 대신 같은 화면 위에 띄우므로, 닫으면 풀던 퀴즈(고른 답·현재 문제)가 그대로 남아 있다.
// 문서 화면의 PdfViewer를 그대로 다시 쓴다. 창 안에서 앞뒤 페이지도 넘겨 볼 수 있다
function PdfSheet({ documentId, documentName, page, onClose }: PdfSheetProps) {
  // 창 안에서 넘겨 보는 페이지. 처음 값만 props에서 받고, 이후는 이 창이 직접 관리한다
  const [currentPage, setCurrentPage] = useState(page)

  useEffect(() => {
    function handleKey(e: KeyboardEvent) {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', handleKey)
    // 창이 열려 있는 동안 뒤의 퀴즈 화면이 같이 스크롤되지 않게 막는다
    const previous = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      window.removeEventListener('keydown', handleKey)
      document.body.style.overflow = previous
    }
  }, [onClose])

  return createPortal(
    <div className={styles.backdrop} onClick={(e) => e.target === e.currentTarget && onClose()}>
      <section className={styles.sheet} role="dialog" aria-modal="true" aria-label={`${documentName} ${page}쪽`}>
        <header className={styles.header}>
          <p className={styles.title}>
            <span className={styles.docName}>{documentName}</span>
            <span className={styles.pageLabel}>근거 {page}쪽</span>
          </p>
          <button type="button" className={styles.close} onClick={onClose} aria-label="닫기">
            ×
          </button>
        </header>
        <div className={styles.body}>
          {/* highlightKey 1: 처음 열 때 근거 페이지를 한 번 깜박여 표시 */}
          <PdfViewer
            fileUrl={apiUrl(`/api/documents/${documentId}/file`)}
            page={currentPage}
            onPageChange={setCurrentPage}
            highlightKey={1}
          />
        </div>
      </section>
    </div>,
    document.body,
  )
}

export default PdfSheet
