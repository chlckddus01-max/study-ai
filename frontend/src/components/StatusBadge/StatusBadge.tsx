import type { DocumentStatus } from '../../types/api'
import styles from './StatusBadge.module.css'

// Record<키 타입, 값 타입>: 상태값마다 표시할 글자와 CSS 클래스를 짝지은 표
const STATUS_INFO: Record<DocumentStatus, { label: string; className: string }> = {
  DONE: { label: '완료', className: styles.done },
  PROCESSING: { label: '처리 중', className: styles.processing },
  FAILED: { label: '실패', className: styles.failed },
}

// props: 부모가 컴포넌트에 넘겨주는 값. <StatusBadge status="DONE" /> 처럼 쓴다.
type Props = {
  status: DocumentStatus
}

function StatusBadge({ status }: Props) {
  const info = STATUS_INFO[status]
  return <span className={`${styles.badge} ${info.className}`}>{info.label}</span>
}

export default StatusBadge
