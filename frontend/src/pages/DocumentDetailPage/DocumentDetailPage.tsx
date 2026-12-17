import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { ApiError } from '../../api/client'
import { createSummary, fetchDocument } from '../../api/documentApi'
import { Skeleton, WakeNotice } from '../../components/Loading/Loading'
import type { DocumentDetail, DocumentSummary } from '../../types/api'
import ChatPanel from './ChatPanel'
import CreateQuizDialog from './CreateQuizDialog'
import PdfViewer from './PdfViewer'
import SummaryPanel from './SummaryPanel'
import styles from './DocumentDetailPage.module.css'

type Tab = 'pdf' | 'chat' | 'summary'

// 폰 탭 버튼 (순서대로)
const TABS: { id: Tab; label: string }[] = [
  { id: 'pdf', label: 'PDF' },
  { id: 'chat', label: '채팅' },
  { id: 'summary', label: '요약' },
]

// SCR-002 문서 상세 + 채팅 (DESIGN.md 6절, 경로 /documents/:documentId)
// 왼쪽 메뉴 없이 상단 바 + 왼쪽 PDF 뷰어 + 오른쪽 채팅.
// PdfViewer와 ChatPanel은 형제라서 서로 직접 말을 못 한다 → 둘이 함께 쓰는 값(지금 페이지)은 부모인 여기서 들고 있는다.
function DocumentDetailPage() {
  const { documentId } = useParams()
  const id = Number(documentId)
  // 주소 뒤 ?page=12 (퀴즈 결과의 "12쪽 보기"로 들어올 때). useSearchParams: 주소의 ? 뒷부분을 읽는다
  const [searchParams] = useSearchParams()
  const startPage = Number(searchParams.get('page')) || 1 // 없거나 숫자가 아니면 1쪽

  const [doc, setDoc] = useState<DocumentDetail | null>(null)
  // 문서를 못 불러왔을 때 보여 줄 문구 (null이면 문제없음)
  const [loadError, setLoadError] = useState<string | null>(null)

  // ── 끌어올린 state ──
  // PDF가 지금 보여 주는 페이지. PdfViewer(보여 주기)와 ChatPanel(출처 클릭으로 바꾸기)이 함께 쓴다.
  const [page, setPage] = useState(startPage)
  // 출처를 누른 횟수. 바뀔 때마다 PdfViewer가 형광펜 표시를 한 번 깜박인다.
  // (같은 12쪽 칩을 두 번 눌러도 page는 그대로 12라서, 다시 깜박이게 하려면 별도 숫자가 필요하다)
  // ?page=로 들어왔으면 처음부터 1 → 그 페이지를 한 번 깜박여 "여기가 근거"라고 알려 준다
  const [highlightKey, setHighlightKey] = useState(startPage > 1 ? 1 : 0)
  // "퀴즈 만들기" 창이 열려 있는지
  const [isQuizDialogOpen, setIsQuizDialogOpen] = useState(false)

  // ── 지금 보고 있는 탭: PDF / 채팅 / 요약 ──
  // 폰(768px 미만): 화면이 좁아 하나만 보여 준다 → 이 값이 어느 칸을 보일지 정한다 (아래 탭 버튼)
  // 데스크톱·태블릿: PDF는 늘 왼쪽에 보이고, 이 값은 오른쪽에 채팅과 요약 중 무엇을 둘지만 정한다
  // ?page=N으로 들어왔으면(퀴즈 결과의 "근거 N쪽 보기") 폰에서도 PDF부터 보여 준다
  const [tab, setTab] = useState<Tab>(startPage > 1 ? 'pdf' : 'chat')
  const sidePanel = tab === 'summary' ? 'summary' : 'chat' // 오른쪽 영역에 무엇을 둘지 (tab에서 계산)
  // 요약 데이터와 상태. 한 번 받아 오면 여기 남아 있어서, 채팅↔요약을 오가도 다시 요청하지 않는다.
  const [summary, setSummary] = useState<DocumentSummary | null>(null)
  const [isSummaryLoading, setIsSummaryLoading] = useState(false)
  const [summaryError, setSummaryError] = useState<string | null>(null)

  // 요약을 서버에 요청한다. useEffect가 아니라 버튼 클릭에서 부르는 이유:
  // 개발 모드(StrictMode)에서는 useEffect가 두 번 실행돼 AI 요약을 두 번 요청할 수 있기 때문.
  async function loadSummary() {
    setIsSummaryLoading(true)
    setSummaryError(null)
    try {
      setSummary(await createSummary(id))
    } catch (e) {
      setSummaryError(e instanceof Error ? e.message : '요약을 만들지 못했어요. 잠시 후 다시 시도해 주세요.')
    } finally {
      setIsSummaryLoading(false)
    }
  }

  // 탭 바꾸기. 요약은 처음 열 때만 요청한다 (실패했으면 "다시 시도"로)
  function selectTab(next: Tab) {
    setTab(next)
    if (next === 'summary' && !summary && !isSummaryLoading && !summaryError) {
      loadSummary()
    }
  }

  // 데스크톱 상단 바의 "요약 보기" ↔ "채팅 보기" 버튼
  function toggleSummary() {
    selectTab(sidePanel === 'summary' ? 'chat' : 'summary')
  }

  // ChatPanel에 넘겨줄 함수: "출처 N쪽이 눌렸다"는 신호를 받아 부모의 state를 바꾼다.
  // 폰에서는 채팅 탭을 보고 있으므로 PDF 탭으로 바꿔 그 페이지를 보여 준다 (데스크톱은 PDF가 이미 옆에 있어서 그대로)
  function handleSourceClick(sourcePage: number) {
    setPage(sourcePage)
    setHighlightKey((k) => k + 1)
    setTab('pdf')
  }

  useEffect(() => {
    let ignore = false
    fetchDocument(id)
      .then((d) => {
        if (!ignore) setDoc(d)
      })
      .catch((e) => {
        if (ignore) return
        // 403: 이 문서가 속한 그룹의 멤버가 아님 / 그 밖(404 등): 없는 문서
        const forbidden = e instanceof ApiError && e.status === 403
        const offline = e instanceof ApiError && e.status === 0
        setLoadError(forbidden ? '접근 권한이 없어요.' : offline ? e.message : '문서를 찾을 수 없어요.')
      })
    return () => {
      ignore = true
    }
  }, [id])

  if (loadError) {
    return (
      <div className={styles.notFound}>
        <p>{loadError}</p>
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
        <Link
          to={doc ? `/groups/${doc.groupId}/documents` : '/'}
          className={styles.back}
          aria-label={doc ? `${doc.groupName}으로 돌아가기` : '메인으로 돌아가기'}
        >
          {/* 폰에서는 화살표만 보이고 그룹 이름은 숨긴다 (문서 제목 자리를 넓게) */}
          ← <span className={styles.backLabel}>{doc?.groupName}</span>
        </Link>
        {/* 문서가 오기 전에는 제목 자리에 회색 막대(스켈레톤) */}
        <h1 className={styles.docTitle}>{doc ? doc.fileName : <Skeleton width="min(240px, 50%)" height={16} />}</h1>
        <div className={styles.actions}>
          {/* 요약을 보고 있을 때는 버튼이 "채팅 보기"로 바뀌고 눌린 모양(activeButton)이 된다 */}
          {/* 폰에서는 이 버튼 대신 아래 "요약" 탭을 쓰므로 CSS로 숨긴다 (summaryToggle) */}
          <button
            type="button"
            className={`${styles.actionButton} ${styles.summaryToggle} ${sidePanel === 'summary' ? styles.activeButton : ''}`}
            onClick={toggleSummary}
            disabled={!doc}
          >
            {sidePanel === 'summary' ? '채팅 보기' : '요약 보기'}
          </button>
          <button
            type="button"
            className={styles.actionButton}
            onClick={() => setIsQuizDialogOpen(true)}
            disabled={!doc}
          >
            퀴즈 만들기
          </button>
        </div>
      </header>

      {/* 폰에서만 보이는 탭 (데스크톱·태블릿은 CSS로 숨김) */}
      <nav className={styles.mobileTabs} role="tablist" aria-label="보기 전환">
        {TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            role="tab"
            aria-selected={tab === t.id}
            className={tab === t.id ? `${styles.mobileTab} ${styles.mobileTabActive}` : styles.mobileTab}
            onClick={() => selectTab(t.id)}
            disabled={!doc}
          >
            {t.label}
          </button>
        ))}
      </nav>

      {/* 5초 넘게 문서가 안 오면 "서버를 깨우는 중" 안내 (무료 서버가 잠들어 있을 때) */}
      <WakeNotice waiting={!doc} className={styles.wakeNotice} />

      {/* 칸마다 activePane 클래스가 붙으면 폰에서 그 칸만 보인다. 데스크톱은 클래스와 상관없이 둘 다 보인다.
          숨긴 칸도 화면에서 없애지 않는다(display: none) → 채팅 대화, PDF 페이지가 탭을 오가도 그대로 남는다 */}
      <div className={styles.body}>
        {/* 2. PDF 뷰어: 부모의 page를 받아서 보여 주고, ‹ › 버튼을 누르면 setPage로 부모 값을 바꾼다 */}
        <div className={tab === 'pdf' ? `${styles.pdfPane} ${styles.activePane}` : styles.pdfPane}>
          {doc ? (
            <PdfViewer
              fileUrl={doc.fileUrl}
              page={page}
              onPageChange={setPage}
              highlightKey={highlightKey}
            />
          ) : (
            // 문서가 오기 전: PDF 뷰어와 같은 모양의 빈 도구 막대 + 페이지 자리
            <div className={styles.pdfSkeleton} role="status" aria-label="문서를 불러오는 중">
              <div className={styles.pdfSkeletonBar}>
                <Skeleton width={120} height={20} />
                <Skeleton width={90} height={20} />
              </div>
              <div className={styles.pdfSkeletonPage}>
                <Skeleton width="45%" height={18} />
                <Skeleton width="90%" />
                <Skeleton width="85%" />
                <Skeleton width="70%" />
                <Skeleton width="88%" />
                <Skeleton width="60%" />
              </div>
            </div>
          )}
        </div>

        {/* 3. 오른쪽: 채팅 또는 요약.
            채팅은 화면에서 숨기기만 하고(hidden) 없애지 않는다 → 요약을 보고 돌아와도 대화가 그대로 남는다.
            출처 칩을 누르면 handleSourceClick이 불려 부모의 page가 바뀐다 → PdfViewer가 다시 그려진다 */}
        <div className={tab !== 'pdf' ? `${styles.side} ${styles.activePane}` : styles.side}>
          <div className={styles.sidePane} hidden={sidePanel !== 'chat'}>
            <ChatPanel documentId={id} onSourceClick={handleSourceClick} />
          </div>
          {sidePanel === 'summary' && (
            <div className={styles.sidePane}>
              <SummaryPanel
                summary={summary}
                isLoading={isSummaryLoading}
                error={summaryError}
                onRetry={loadSummary}
              />
            </div>
          )}
        </div>
      </div>

      {isQuizDialogOpen && <CreateQuizDialog documentId={id} onClose={() => setIsQuizDialogOpen(false)} />}
    </div>
  )
}

export default DocumentDetailPage
