import { useEffect } from 'react'
import type { ReactNode } from 'react'
import { createPortal } from 'react-dom'
import styles from './PdfSheet.module.css'

type PdfSheetProps = {
  label: string // 화면 낭독기용 창 이름
  onClose: () => void
  children: ReactNode // 창 안에 넣을 내용 (SourcePdf)
}

// 폰(768px 미만)에서 화면 아래에서 올라오는 창 (바텀 시트).
// 같은 화면 위에 띄우므로, 닫으면 풀던 퀴즈(고른 답·현재 문제)가 그대로 남아 있다
function PdfSheet({ label, onClose, children }: PdfSheetProps) {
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
      <section className={styles.sheet} role="dialog" aria-modal="true" aria-label={label}>
        {children}
      </section>
    </div>,
    document.body,
  )
}

export default PdfSheet
