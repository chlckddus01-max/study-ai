import { useEffect, useRef, useState } from 'react'
import { Page } from 'react-pdf'
import type { LoadedPdf, PdfStatus } from '../../pdf/useLoadedPdf'
import styles from './SourcePagePanel.module.css'

const MIN_SCALE = 0.5
const MAX_SCALE = 2.5
const SCALE_STEP = 0.25

type SourcePagePanelProps = {
  documentName: string
  page: number // 보여 줄 근거 페이지 (이 한 장만)
  pdf: LoadedPdf | null // 퀴즈 화면이 한 번 받아 둔 PDF
  status: PdfStatus
  onRetry: () => void // 받기에 실패했을 때 "다시 시도"
  onClose: () => void
}

// 퀴즈 근거 페이지: PDF에서 그 페이지 한 장만 보여 준다.
// 다른 페이지로 넘기는 버튼은 일부러 두지 않는다 (문제를 푸는 중이라 근거 한 장만 보게). 확대·축소와 닫기만.
// 넓은 화면은 퀴즈 오른쪽 칸, 폰은 아래에서 올라오는 창(PdfSheet) 안에 이 컴포넌트를 넣는다.
function SourcePagePanel({ documentName, page, pdf, status, onRetry, onClose }: SourcePagePanelProps) {
  const [scale, setScale] = useState(1)

  // 칸 폭에 맞추기: react-pdf의 <Page width>는 px 숫자만 받아서, 칸의 실제 폭을 재서 넘긴다
  const areaRef = useRef<HTMLDivElement>(null)
  const [areaWidth, setAreaWidth] = useState(0)
  useEffect(() => {
    const area = areaRef.current
    if (!area) return
    const observer = new ResizeObserver((entries) => {
      const width = entries[0].contentRect.width
      if (width > 0) setAreaWidth(Math.floor(width))
    })
    observer.observe(area)
    return () => observer.disconnect()
  }, [])
  const pageWidth = Math.round((areaWidth || 360) * scale)

  // 근거 페이지가 PDF 쪽수보다 크면(AI가 잘못 적은 경우) 마지막 쪽
  const shownPage = pdf ? Math.min(Math.max(page, 1), pdf.numPages) : page

  return (
    <div className={styles.panel}>
      <header className={styles.header}>
        <p className={styles.title}>
          <span className={styles.pageLabel}>근거 {shownPage}쪽</span>
          <span className={styles.docName}>{documentName}</span>
        </p>
        <div className={styles.zoom}>
          <button
            type="button"
            className={styles.zoomButton}
            onClick={() => setScale((s) => Math.max(MIN_SCALE, s - SCALE_STEP))}
            disabled={scale <= MIN_SCALE}
            aria-label="축소"
          >
            −
          </button>
          <span className={styles.zoomValue}>{Math.round(scale * 100)}%</span>
          <button
            type="button"
            className={styles.zoomButton}
            onClick={() => setScale((s) => Math.min(MAX_SCALE, s + SCALE_STEP))}
            disabled={scale >= MAX_SCALE}
            aria-label="확대"
          >
            +
          </button>
        </div>
        <button type="button" className={styles.close} onClick={onClose} aria-label="PDF 닫기">
          ×
        </button>
      </header>

      {/* 확대하면 가로·세로로 스크롤 */}
      <div ref={areaRef} className={styles.body}>
        {status === 'error' ? (
          <div className={styles.message}>
            <p>PDF를 불러오지 못했어요.</p>
            <button type="button" className={styles.retry} onClick={onRetry}>
              다시 시도
            </button>
          </div>
        ) : pdf ? (
          // Page에 pdf를 직접 넘긴다 (Document로 감싸지 않음): 퀴즈 화면이 받아 둔 문서를 그대로 쓰므로
          // 창을 닫았다 다시 열어도 파일을 다시 받지 않는다
          <div className={styles.pageWrap}>
            <Page
              pdf={pdf}
              pageNumber={shownPage}
              width={pageWidth}
              suspense={false} // 페이지를 그리는 동안 화면 전체가 멈추지 않게 (아래 loading을 대신 보여 줌)
              renderAnnotationLayer={false} // PDF 속 링크는 쓰지 않는다 (다른 페이지로 이동하는 링크도 막기)
              loading={<div className={styles.paper} style={{ width: pageWidth }} />}
            />
          </div>
        ) : (
          // 받는 중: 빈 종이 + 문구
          <div className={styles.loading} role="status">
            <div className={styles.paper} style={{ width: pageWidth }} />
            <p className={styles.loadingText}>PDF를 불러오는 중…</p>
          </div>
        )}
      </div>
    </div>
  )
}

export default SourcePagePanel
