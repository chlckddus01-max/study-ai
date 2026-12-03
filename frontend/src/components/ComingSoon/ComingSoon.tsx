import { Link } from 'react-router'
import styles from './ComingSoon.module.css'

type Props = {
  title: string
  description?: string // ?: 넘겨도 되고 안 넘겨도 되는 선택 props
}

// 아직 구현하지 않은 화면에 공통으로 쓰는 "준비 중" 안내
function ComingSoon({ title, description }: Props) {
  return (
    <section className={styles.wrap}>
      <p className={styles.badge}>준비 중</p>
      <h1 className={styles.title}>{title}</h1>
      {description && <p className={styles.description}>{description}</p>}
      {/* Link: 페이지 전체를 새로고침하지 않고 URL만 바꿔 화면을 전환한다 (<a> 대신 사용) */}
      <Link to="/" className={styles.home}>
        ← 메인으로
      </Link>
    </section>
  )
}

export default ComingSoon
