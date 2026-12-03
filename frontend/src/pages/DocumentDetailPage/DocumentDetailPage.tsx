import { Link, useParams } from 'react-router'
import ComingSoon from '../../components/ComingSoon/ComingSoon'
import styles from './DocumentDetailPage.module.css'

// SCR-002 문서 상세 + 채팅 (/documents/:documentId) — 왼쪽 메뉴 없이 상단 바만 쓰는 화면. 구현 전 "준비 중"
function DocumentDetailPage() {
  const { documentId } = useParams()

  return (
    <div className={styles.page}>
      <header className={styles.topBar}>
        <Link to="/" className={styles.logo}>
          study<span className={styles.logoDot}>·</span>ai
        </Link>
      </header>
      <main className={styles.content}>
        <ComingSoon
          title={`문서 #${documentId}`}
          description="PDF 뷰어와 AI 질의응답 화면은 다음 단계에서 만들어요."
        />
      </main>
    </div>
  )
}

export default DocumentDetailPage
