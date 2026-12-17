import { useEffect, useRef, useState } from 'react'
import type { DragEvent } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import { fetchGroup, fetchGroupDocuments, retryDocument, uploadDocument } from '../../api/groupApi'
import StatusBadge from '../../components/StatusBadge/StatusBadge'
import type { GroupDetail, GroupDocument } from '../../types/api'
import { formatMonthDot } from '../../utils/date'
import GroupProgress from './GroupProgress'
import GroupQuizList from './GroupQuizList'
import GroupSettingsDialog from './GroupSettingsDialog'
import { Skeleton, SkeletonRows, WakeNotice } from '../../components/Loading/Loading'
import styles from './GroupDocumentsPage.module.css'

// 탭 종류. 이 세 문자열 중 하나만 허용하는 유니온 타입 (DocumentStatus와 같은 방식)
type Tab = 'documents' | 'quiz' | 'progress'

const MAX_FILE_SIZE = 10 * 1024 * 1024 // 10MB (백엔드와 같은 제한. 미리 막아서 큰 파일을 보내는 시간을 아낀다)

const TABS: { id: Tab; label: string; ready: boolean }[] = [
  { id: 'documents', label: '문서', ready: true },
  { id: 'quiz', label: '퀴즈', ready: true },
  { id: 'progress', label: '학습 현황', ready: true },
]

// SCR-001 그룹 문서 화면 (DESIGN.md 6절, 경로 /groups/:groupId/documents)
function GroupDocumentsPage() {
  // useParams: URL의 :groupId 자리에 있는 값을 꺼낸다. (/groups/2/documents → "2")
  // URL 값은 항상 문자열이라 Number()로 숫자로 바꾼다.
  const { groupId } = useParams()
  const id = Number(groupId)

  const [group, setGroup] = useState<GroupDetail | null>(null)
  const [documents, setDocuments] = useState<GroupDocument[]>([])
  // 그룹 화면을 열 수 없을 때의 문구 (멤버가 아님 403, 없는 그룹 404 등). null이면 문제없음
  const [loadError, setLoadError] = useState<string | null>(null)
  // 문서 목록 응답(성공이든 실패든)을 받은 그룹 id. 지금 그룹(id)과 같으면 "다 불러왔음".
  // true/false 대신 id를 기억하는 이유: 다른 그룹으로 옮기면 id가 달라져 자동으로 "불러오는 중"이 된다
  const [loadedId, setLoadedId] = useState<number | null>(null)
  const isLoaded = loadedId === id
  // 지금 선택된 탭. 데이터가 아니라 "화면 상태"도 useState로 기억한다.
  const [activeTab, setActiveTab] = useState<Tab>('documents')
  const [isSettingsOpen, setIsSettingsOpen] = useState(false) // "그룹 설정" 창이 열려 있는지

  // 업로드 상태
  const [isUploading, setIsUploading] = useState(false)
  const [uploadError, setUploadError] = useState<string | null>(null)
  const [isDragging, setIsDragging] = useState(false) // 파일을 끌고 영역 위에 올라와 있는지 (테두리 강조용)
  // 숨겨 둔 <input type="file">을 가리키는 ref. "파일 선택" 버튼을 누르면 이 input을 대신 클릭한다.
  const fileInputRef = useRef<HTMLInputElement>(null)

  // [id]: id가 바뀔 때마다 다시 실행된다.
  // 왼쪽 메뉴에서 다른 그룹을 누르면 URL만 바뀌고 이 컴포넌트는 그대로 재사용되므로,
  // id를 지켜보고 있다가 새 그룹의 데이터를 다시 불러와야 한다.
  useEffect(() => {
    // 응답이 오기 전에 다른 그룹으로 이동하면, 늦게 온 이전 그룹 응답은 무시한다.
    let ignore = false
    fetchGroup(id)
      .then((g) => {
        if (!ignore) setGroup(g)
      })
      .catch(() => {
        // 실패 이유(403 등)는 아래 문서 목록 요청의 catch에서 화면에 보여 준다 (같은 이유로 둘 다 실패한다)
      })
    fetchGroupDocuments(id)
      .then((docs) => {
        if (ignore) return
        setDocuments(docs)
        setLoadError(null) // 다른 그룹에서 보던 오류 문구가 남아 있으면 지운다
        setLoadedId(id)
      })
      // 실패 이유를 화면에 보여 준다. catch가 없으면 "처리되지 않은 Promise 오류"가 콘솔에 남는다
      .catch((e) => {
        if (ignore) return
        setDocuments([])
        setLoadError(groupLoadErrorMessage(e))
        setLoadedId(id)
      })
    // return 함수(정리 함수): 다음 실행 직전이나 화면에서 사라질 때 React가 호출한다.
    return () => {
      ignore = true
    }
  }, [id])

  // ── 처리 중인 문서가 있으면 2초마다 목록을 다시 불러와 진행률을 갱신한다 (폴링) ──
  // 서버가 "다 됐어요"라고 먼저 알려 주는 방법(SSE, 웹소켓)도 있지만, 몇 초 간격으로 묻는 방식이 가장 단순하다.
  // 값이 아니라 "처리 중인 문서가 있는가"(true/false)를 지켜본다 → 진행률이 바뀔 때마다 타이머를 새로 만들지 않는다.
  const hasProcessing = documents.some((d) => d.status === 'PROCESSING')
  useEffect(() => {
    if (!hasProcessing) return // 처리 중인 문서가 없으면 타이머를 만들지 않는다

    // setInterval: 2000ms마다 안의 함수를 반복 실행
    const timer = setInterval(() => {
      fetchGroupDocuments(id)
        .then(setDocuments)
        .catch(() => {}) // 한 번 실패해도 다음 2초 뒤에 다시 시도하면 되므로 무시
    }, 2000)
    // 정리 함수: 처리 중인 문서가 없어지거나 화면을 떠나면 타이머를 멈춘다 (안 멈추면 계속 요청을 보낸다)
    return () => clearInterval(timer)
  }, [hasProcessing, id])

  // "다시 시도" 버튼: 서버에 재처리를 요청하고, 응답(PROCESSING 상태)으로 그 줄만 바꿔 끼운다
  // → hasProcessing이 true가 되면서 위의 폴링이 다시 시작된다
  async function handleRetry(documentId: number) {
    try {
      const updated = await retryDocument(documentId)
      // 다시 시도 응답에는 올린 사람 닉네임이 없어서, 원래 줄의 이름을 그대로 둔다
      setDocuments((prev) =>
        prev.map((d) => (d.id === documentId ? { ...updated, uploaderName: d.uploaderName } : d)),
      )
    } catch (e) {
      const message = e instanceof Error ? e.message : '다시 시도하지 못했어요.'
      // 실패 이유를 그 줄의 에러 문구 자리에 보여 준다
      setDocuments((prev) => prev.map((d) => (d.id === documentId ? { ...d, errorMessage: message } : d)))
    }
  }

  // 파일 선택·끌어다 놓기 둘 다 여기로 온다
  async function handleFiles(files: FileList | null) {
    const file = files?.[0] // 여러 개를 골라도 첫 번째만
    if (!file || isUploading) return

    // 서버에 보내기 전에 화면에서 먼저 확인 (최종 확인은 서버가 한 번 더 한다)
    if (!file.name.toLowerCase().endsWith('.pdf')) {
      setUploadError('PDF 파일만 올릴 수 있어요')
      return
    }
    if (file.size > MAX_FILE_SIZE) {
      setUploadError('10MB 이하 PDF만 올릴 수 있어요')
      return
    }

    setUploadError(null)
    setIsUploading(true)
    try {
      const doc = await uploadDocument(id, file)
      // 새 문서를 목록 맨 앞에 추가 → 화면에 바로 나타난다 (목록을 다시 불러오지 않아도 됨)
      setDocuments((prev) => [doc, ...prev])
    } catch (e) {
      // uploadDocument가 던진 Error의 문구를 그대로 보여 준다
      setUploadError(e instanceof Error ? e.message : '업로드에 실패했어요. 다시 시도해 주세요.')
    } finally {
      // 성공·실패 상관없이 실행. 같은 파일을 다시 골라도 onChange가 일어나도록 input을 비운다
      setIsUploading(false)
      if (fileInputRef.current) fileInputRef.current.value = ''
    }
  }

  // 끌어다 놓기: dragover에서 preventDefault를 해야 브라우저가 "여기에 놓아도 된다"고 판단한다.
  // (안 하면 PDF를 놓았을 때 브라우저가 그 파일을 새 탭처럼 열어 버린다)
  function handleDragOver(e: DragEvent<HTMLElement>) {
    e.preventDefault()
    setIsDragging(true)
  }

  function handleDrop(e: DragEvent<HTMLElement>) {
    e.preventDefault()
    setIsDragging(false)
    handleFiles(e.dataTransfer.files)
  }

  if (loadError) {
    return (
      <div className={styles.page}>
        <p className={styles.loadError}>{loadError}</p>
      </div>
    )
  }

  return (
    <div className={styles.page}>
      <header>
        {/* 왼쪽: "스터디 그룹" + 그룹 이름, 오른쪽: 그룹 설정 버튼 */}
        <div className={styles.headerTop}>
          <div>
            <p className={styles.label}>스터디 그룹</p>
            {/* group?.name: group이 null이면 에러 대신 undefined → 아무것도 안 그림 (데이터 오기 전) */}
            <h1 className={styles.title}>{group ? group.name : <Skeleton width={180} height={26} />}</h1>
          </div>
          {group && (
            <button type="button" className={styles.settingsButton} onClick={() => setIsSettingsOpen(true)}>
              그룹 설정
            </button>
          )}
        </div>
        {group?.description && <p className={styles.description}>{group.description}</p>}
        {/* 멤버 수 + 초대 코드 (그룹 정보가 온 뒤에만) */}
        {group && (
          <div className={styles.groupMeta}>
            <span>멤버 {group.memberCount}명</span>
            <span className={styles.metaDivider} />
            <InviteCode code={group.inviteCode} />
          </div>
        )}
      </header>

      {/* 5초 넘게 응답이 없으면 "서버를 깨우는 중" 안내 */}
      <WakeNotice waiting={!isLoaded} className={styles.wakeNotice} />

      {/* 그룹 설정 창: 열려 있을 때만 그린다. 방장 넘기기 등으로 바뀐 그룹 정보는 onChanged로 받아 화면에 반영 */}
      {isSettingsOpen && group && (
        <GroupSettingsDialog group={group} onChanged={setGroup} onClose={() => setIsSettingsOpen(false)} />
      )}

      {/* 탭 */}
      <nav className={styles.tabs}>
        {TABS.map((tab) => (
          <button
            key={tab.id}
            type="button"
            className={tab.id === activeTab ? `${styles.tab} ${styles.activeTab}` : styles.tab}
            // onClick: 클릭하면 실행할 함수. () => ... 로 감싸야 "클릭할 때" 실행된다.
            onClick={() => setActiveTab(tab.id)}
          >
            {tab.label}
            {!tab.ready && <span className={styles.soon}>예정</span>}
          </button>
        ))}
      </nav>

      {activeTab === 'documents' ? (
        <>
          {/* 업로드 영역: 파일 선택 버튼 또는 끌어다 놓기 → POST /api/groups/:groupId/documents */}
          <section
            className={isDragging ? `${styles.upload} ${styles.uploadDragging}` : styles.upload}
            onDragOver={handleDragOver}
            onDragLeave={() => setIsDragging(false)}
            onDrop={handleDrop}
          >
            <p className={styles.uploadTitle}>PDF 파일을 여기로 끌어다 놓으세요</p>
            <p className={styles.uploadSub}>
              {isUploading
                ? '문서를 올리고 글자를 읽는 중이에요…'
                : '올린 문서는 AI가 읽고 질문에 답할 수 있게 준비해요 · 10MB 이하'}
            </p>
            {/* 진짜 파일 선택 창은 이 input이 연다. 기본 모양이 투박해서 숨기고, 아래 버튼으로 대신 누른다 */}
            <input
              ref={fileInputRef}
              type="file"
              accept="application/pdf,.pdf"
              hidden
              onChange={(e) => handleFiles(e.target.files)}
            />
            <button
              type="button"
              className={styles.uploadButton}
              onClick={() => fileInputRef.current?.click()}
              disabled={isUploading}
            >
              {isUploading ? '올리는 중…' : '파일 선택'}
            </button>
            {uploadError && <p className={styles.uploadError}>{uploadError}</p>}
          </section>

          <section>
            <h2 className={styles.sectionTitle}>{isLoaded ? `문서 ${documents.length}개` : '문서'}</h2>
            {/* 칸 제목. 아래 행과 같은 .row 격자를 써서 칸 위치가 맞는다 */}
            <div className={`${styles.row} ${styles.headerRow}`}>
              <span>파일명</span>
              <span>올린 사람</span>
              <span>날짜</span>
              <span className={styles.statusCell}>상태</span>
            </div>
            {!isLoaded && <SkeletonRows rows={3} />}
            <ul className={styles.list}>
              {documents.map((doc) => (
                // 컴포넌트에 key를 줄 때도 똑같이 쓴다. doc 객체 하나를 통째로 props로 넘긴다.
                <DocumentRow key={doc.id} doc={doc} onRetry={handleRetry} />
              ))}
            </ul>
            {isLoaded && documents.length === 0 && <p className={styles.empty}>아직 올린 문서가 없어요.</p>}
          </section>
        </>
      ) : activeTab === 'quiz' ? (
        <GroupQuizList groupId={id} />
      ) : (
        <GroupProgress groupId={id} />
      )}
    </div>
  )
}

// 초대 코드 + 복사 버튼. 복사하면 2초 동안 "복사했어요"로 바뀐다
function InviteCode({ code }: { code: string }) {
  const [copied, setCopied] = useState(false)

  async function copy() {
    try {
      // navigator.clipboard: 브라우저의 클립보드(복사·붙여넣기 공간). https나 localhost에서만 쓸 수 있다
      await navigator.clipboard.writeText(code)
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } catch {
      // 복사가 막힌 환경이면 코드를 직접 선택해서 복사하면 된다 (코드는 화면에 그대로 보인다)
    }
  }

  return (
    <span className={styles.invite}>
      초대 코드 <code className={styles.inviteCode}>{code}</code>
      <button type="button" className={styles.copyButton} onClick={copy}>
        {copied ? '복사했어요' : '복사'}
      </button>
    </span>
  )
}

// 그룹을 못 불러온 이유 → 화면 문구
function groupLoadErrorMessage(e: unknown): string {
  if (e instanceof ApiError && e.status === 403) return '접근 권한이 없어요. 초대 코드로 그룹에 참여해 주세요.'
  if (e instanceof ApiError && e.status === 404) return '그룹을 찾을 수 없어요.'
  return e instanceof Error ? e.message : '그룹을 불러오지 못했어요.'
}

// 문서 목록의 한 줄: 파일명 / 올린 사람 / 날짜 / 상태 네 칸. 이 화면에서만 쓰므로 같은 파일 안에 둔다.
// onRetry: "다시 시도"를 눌렀을 때 부를 함수. 목록 state는 부모가 가지고 있어서 부모의 함수를 받아 쓴다.
function DocumentRow({ doc, onRetry }: { doc: GroupDocument; onRetry: (documentId: number) => void }) {
  // 네 칸의 내용. 완료 문서는 Link로, 나머지는 div로 감싸므로 내용을 한 번만 만들어 둔다.
  const cells = (
    <>
      {/* 1칸: 파일명 (처리 중이면 진행률 막대, 실패면 실패 이유를 아래에) */}
      <div className={styles.nameCell}>
        <p className={styles.rowMain}>{doc.fileName}</p>

        {doc.status === 'PROCESSING' && (
          <div className={styles.progress}>
            <div className={styles.progressTrack}>
              {/* style={{ }}: 값이 바뀌는 스타일은 CSS 파일 대신 여기서 직접 준다.
                  바깥 {}는 "JS 값", 안쪽 {}는 "객체" */}
              <div className={styles.progressFill} style={{ width: `${doc.progress ?? 0}%` }} />
            </div>
            <span className={styles.progressText}>{doc.progress ?? 0}%</span>
          </div>
        )}

        {doc.status === 'FAILED' && <p className={styles.error}>{doc.errorMessage}</p>}
      </div>

      {/* 2칸: 올린 사람, 3칸: 날짜 */}
      <span className={styles.cell}>{doc.uploaderName}</span>
      <span className={styles.cell}>{formatMonthDot(doc.uploadedAt)}</span>

      {/* 4칸: 상태 (실패면 다시 시도 버튼도 → 서버에 재처리 요청) */}
      <div className={styles.statusCell}>
        {doc.status === 'FAILED' && (
          <button type="button" className={styles.retryButton} onClick={() => onRetry(doc.id)}>
            다시 시도
          </button>
        )}
        <StatusBadge status={doc.status} />
      </div>
    </>
  )

  return (
    <li>
      {doc.status === 'DONE' ? (
        // 완료된 문서만 문서 상세(채팅) 화면으로 이동
        <Link to={`/documents/${doc.id}`} className={`${styles.row} ${styles.clickable}`}>
          {cells}
        </Link>
      ) : (
        <div className={styles.row}>{cells}</div>
      )}
    </li>
  )
}

export default GroupDocumentsPage
