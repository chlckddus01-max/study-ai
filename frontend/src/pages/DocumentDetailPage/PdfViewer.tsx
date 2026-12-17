import { useEffect, useMemo, useRef, useState } from 'react'
import type { KeyboardEvent } from 'react'
import { Document, Page, pdfjs } from 'react-pdf'
// PDF 위에 글자 선택 레이어, 링크 레이어를 올리기 위한 react-pdf 기본 CSS
import 'react-pdf/dist/Page/TextLayer.css'
import 'react-pdf/dist/Page/AnnotationLayer.css'
import { useAuthStore } from '../../stores/authStore'
import styles from './PdfViewer.module.css'

// PDF 해석은 무거워서 화면이 멈추지 않도록 별도 스레드(Web Worker)에서 한다. 그 파일 위치를 알려 준다.
// react-pdf 안내대로 <Document>를 쓰는 이 파일에서 설정해야 한다.
pdfjs.GlobalWorkerOptions.workerSrc = new URL(
  'pdfjs-dist/build/pdf.worker.min.mjs',
  import.meta.url,
).toString()

// 한글 PDF 중에는 글꼴을 파일 안에 넣지 않고 "명조/고딕을 써라"는 이름만 적어 둔 것이 많다.
// 그런 PDF를 그리려면 pdf.js에 CMap(글자 코드 → 유니코드 변환표)과 기본 글꼴 데이터가 필요하다.
// 없으면 영어·숫자만 보이고 한글 자리가 비어 버린다.
// 지금은 설치된 pdfjs와 같은 버전의 파일을 CDN(unpkg)에서 받는다. (배포 때는 직접 서빙하는 방식으로 바꿀 수 있음)
// 컴포넌트 밖에 둔 이유: 렌더링마다 새 객체가 만들어지면 react-pdf가 "옵션이 바뀌었다"며 PDF를 다시 불러온다.
const PDF_OPTIONS = {
  cMapUrl: `https://unpkg.com/pdfjs-dist@${pdfjs.version}/cmaps/`,
  cMapPacked: true,
  standardFontDataUrl: `https://unpkg.com/pdfjs-dist@${pdfjs.version}/standard_fonts/`,
}

const MIN_SCALE = 0.5
const MAX_SCALE = 2
const SCALE_STEP = 0.25
const DEFAULT_WIDTH = 560 // 칸 폭을 재기 전(첫 화면)에 쓰는 페이지 폭(px)
const MAX_FIT_WIDTH = 760 // 넓은 화면에서 100%가 너무 커지지 않게 하는 상한

type PdfViewerProps = {
  fileUrl: string
  page: number // 보여 줄 페이지 (부모가 들고 있는 값)
  onPageChange: (page: number) => void // 페이지를 바꾸고 싶을 때 부모에게 알리는 함수
  highlightKey: number // 이 숫자가 바뀔 때마다 형광펜 표시를 한 번 깜박인다 (0이면 표시 안 함)
}

function PdfViewer({ fileUrl, page, onPageChange, highlightKey }: PdfViewerProps) {
  // 전체 쪽수: PDF를 다 읽어야 알 수 있다. 읽기 전에는 0
  const [numPages, setNumPages] = useState(0)
  // 확대 배율: 이 컴포넌트 안에서만 쓰므로 부모로 올리지 않고 여기 둔다
  const [scale, setScale] = useState(1)

  // ── 칸 폭에 맞추기 ──
  // react-pdf의 <Page width>는 px 숫자만 받아서, CSS(100%)로는 맞출 수 없다.
  // 그래서 PDF가 들어갈 칸(canvasArea)의 실제 폭을 재서 숫자로 넘긴다. 100%(scale 1) = 칸 폭에 딱 맞춤.
  // useRef: 화면 요소(div)를 직접 가리키는 손잡이. 폭을 재려면 실제 요소가 필요하다
  const areaRef = useRef<HTMLDivElement>(null)
  const [areaWidth, setAreaWidth] = useState(0)

  useEffect(() => {
    const area = areaRef.current
    if (!area) return
    // ResizeObserver: 요소의 크기가 바뀔 때마다 알려 준다 (창 크기 변경, 폰 회전, 탭 전환 등)
    const observer = new ResizeObserver((entries) => {
      const width = entries[0].contentRect.width // 안쪽 여백(padding)을 뺀 폭
      // 폰에서 다른 탭을 보고 있으면 이 칸이 숨겨져(display: none) 폭이 0이 된다. 그때는 이전 값을 그대로 둔다
      if (width > 0) setAreaWidth(Math.floor(width))
    })
    observer.observe(area)
    return () => observer.disconnect() // 화면에서 사라질 때 관찰을 멈춘다
  }, [])

  const fitWidth = areaWidth > 0 ? Math.min(areaWidth, MAX_FIT_WIDTH) : DEFAULT_WIDTH
  const pageWidth = Math.round(fitWidth * scale)

  // PDF 원본도 로그인한 그룹 멤버만 받을 수 있어서, react-pdf가 파일을 받을 때 토큰 헤더를 붙여야 한다.
  // useMemo: 주소나 토큰이 바뀔 때만 새 객체를 만든다.
  // 렌더링마다 새 객체를 넘기면 react-pdf가 "파일이 바뀌었다"며 PDF를 처음부터 다시 받는다.
  const token = useAuthStore((s) => s.token)
  const file = useMemo(
    () => ({ url: fileUrl, httpHeaders: token ? { Authorization: `Bearer ${token}` } : {} }),
    [fileUrl, token],
  )

  // 출처가 실제 쪽수보다 큰 번호를 가리켜도 마지막 쪽까지만 보여 준다
  const currentPage = numPages > 0 ? Math.min(Math.max(page, 1), numPages) : page

  // 페이지 입력칸에 "입력 중인" 글자. null이면 입력 중이 아니라는 뜻 → 칸에 현재 페이지를 보여 준다.
  // 입력 중일 때만 따로 들고 있다가, Enter를 누르거나 칸을 벗어나면 다시 null로 돌린다.
  const [pageInput, setPageInput] = useState<string | null>(null)

  function handlePageKeyDown(e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'Enter') {
      const target = Number(pageInput)
      // Number.isInteger: 정수인지 확인 (빈 칸이면 Number('') = 0 이라 아래 범위 검사에서 걸러진다)
      if (Number.isInteger(target) && target >= 1 && target <= numPages) {
        onPageChange(target) // 올바른 번호면 부모에게 페이지 변경 요청
      }
      // 올바르든 아니든 입력 상태를 지운다 → 칸에는 (바뀐 또는 원래) 현재 페이지가 다시 보인다
      setPageInput(null)
      e.currentTarget.blur() // 입력칸에서 빠져나옴 (다시 누르면 숫자 전체가 선택돼서 바로 새로 칠 수 있다)
    } else if (e.key === 'Escape') {
      setPageInput(null) // 입력 취소 → 원래 페이지로
      e.currentTarget.blur()
    }
  }

  return (
    <section className={styles.viewer}>
      {/* 위쪽 도구 막대: 페이지 이동 + 확대·축소 */}
      <div className={styles.toolbar}>
        <div className={styles.group}>
          <button
            type="button"
            className={styles.iconButton}
            onClick={() => onPageChange(currentPage - 1)}
            disabled={currentPage <= 1}
            aria-label="이전 페이지"
          >
            ‹
          </button>
          <span className={styles.pageText}>
            <input
              className={styles.pageInput}
              // 입력 중이면 친 글자, 아니면 현재 페이지 (?? : 왼쪽이 null이면 오른쪽 값)
              value={pageInput ?? String(currentPage)}
              // 숫자 말고 다른 글자는 지운다 (\D = 숫자가 아닌 글자)
              onChange={(e) => setPageInput(e.target.value.replace(/\D/g, ''))}
              onKeyDown={handlePageKeyDown}
              onFocus={(e) => e.target.select()} // 칸을 누르면 숫자 전체 선택 → 바로 덮어쓰기
              onBlur={() => setPageInput(null)} // Enter 없이 칸을 벗어나면 원래 페이지로 되돌림
              inputMode="numeric" // 모바일에서 숫자 키패드
              disabled={numPages === 0}
              aria-label="페이지 번호"
            />
            / {numPages || '-'}쪽
          </span>
          <button
            type="button"
            className={styles.iconButton}
            onClick={() => onPageChange(currentPage + 1)}
            disabled={numPages === 0 || currentPage >= numPages}
            aria-label="다음 페이지"
          >
            ›
          </button>
        </div>

        <div className={styles.group}>
          <button
            type="button"
            className={styles.iconButton}
            onClick={() => setScale((s) => Math.max(MIN_SCALE, s - SCALE_STEP))}
            disabled={scale <= MIN_SCALE}
            aria-label="축소"
          >
            −
          </button>
          <span className={styles.scaleText}>{Math.round(scale * 100)}%</span>
          <button
            type="button"
            className={styles.iconButton}
            onClick={() => setScale((s) => Math.min(MAX_SCALE, s + SCALE_STEP))}
            disabled={scale >= MAX_SCALE}
            aria-label="확대"
          >
            +
          </button>
        </div>
      </div>

      {/* PDF 본문 (넘치면 이 영역만 스크롤) */}
      <div ref={areaRef} className={styles.canvasArea}>
        {/* suspense={false}: react-pdf 11은 기본으로 PDF를 다 받을 때까지 화면 그리기를 "멈추게"(Suspense) 한다.
            그러면 문서 제목·도구 막대까지 PDF 다운로드가 끝날 때까지 안 보인다 → 끄고 아래 loading 문구를 대신 보여 준다.
            (file·PDF_OPTIONS는 useMemo·컴포넌트 밖 상수라 다시 그려도 PDF를 새로 받지 않는다) */}
        <Document
          suspense={false}
          file={file}
          options={PDF_OPTIONS}
          // PDF를 다 읽으면 호출된다. 여기서 전체 쪽수를 알게 된다.
          onLoadSuccess={(pdf) => setNumPages(pdf.numPages)}
          loading={<p className={styles.message}>PDF를 불러오는 중…</p>}
          error={<p className={styles.message}>PDF를 불러오지 못했어요.</p>}
        >
          <div className={styles.pageWrap}>
            <Page
              suspense={false} // 페이지를 넘길 때도 화면 전체가 멈추지 않게 (새 페이지 자리에 빈 종이를 먼저)
              pageNumber={currentPage}
              width={pageWidth}
              loading={<div className={styles.pageLoading} style={{ width: pageWidth }} />}
            />
            {/* 형광펜 표시: key가 바뀌면 React가 이 div를 새로 만든다 → CSS 애니메이션이 처음부터 다시 재생.
                PDF(Page)는 그대로 두고 위에 얹은 얇은 막만 새로 만들어서 깜박임 없이 강조한다. */}
            {highlightKey > 0 && <div key={highlightKey} className={styles.highlight} />}
          </div>
        </Document>
      </div>
    </section>
  )
}

export default PdfViewer
