import type { CSSProperties } from 'react'
import { useIsSlow } from '../../hooks/useIsSlow'
import styles from './Loading.module.css'

type SkeletonProps = {
  width?: CSSProperties['width'] // 예: '60%', 180
  height?: CSSProperties['height'] // 기본 14px (글자 한 줄 높이)
  className?: string
}

// 스켈레톤: 데이터가 오기 전에 "여기에 글자·그림이 들어올 자리"를 회색 막대로 미리 보여 준다.
// 빈 화면보다 덜 답답하고, 데이터가 와도 배치가 크게 흔들리지 않는다
export function Skeleton({ width = '100%', height = 14, className }: SkeletonProps) {
  return (
    <span
      className={className ? `${styles.skeleton} ${className}` : styles.skeleton}
      style={{ width, height }}
      aria-hidden="true" // 화면 낭독기는 읽지 않는다 (대신 WakeNotice·"불러오는 중" 문구를 읽는다)
    />
  )
}

// 목록 자리 스켈레톤: 두 줄짜리 행 rows개 (제목 줄 + 작은 설명 줄)
export function SkeletonRows({ rows = 3 }: { rows?: number }) {
  return (
    <div className={styles.rows} role="status" aria-label="불러오는 중">
      {/* Array.from({ length: 3 }): [undefined, undefined, undefined] → 3번 반복해서 그리기 */}
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className={styles.row}>
          <Skeleton width={`${60 - i * 12}%`} />
          <Skeleton width="28%" height={11} />
        </div>
      ))}
    </div>
  )
}

type WakeNoticeProps = {
  waiting: boolean // 지금 응답을 기다리는 중인지
  className?: string
}

// 5초 넘게 응답이 없으면 나타나는 안내 (무료 서버가 잠에서 깨는 중일 수 있어서)
export function WakeNotice({ waiting, className }: WakeNoticeProps) {
  const isSlow = useIsSlow(waiting)
  if (!isSlow) return null
  return (
    // role="status": 화면 낭독기가 이 문구가 나타났음을 읽어 준다
    <p className={className ? `${styles.wake} ${className}` : styles.wake} role="status">
      <span className={styles.spinner} aria-hidden="true" />
      서버를 깨우는 중이에요. 최대 1분 정도 걸릴 수 있어요
    </p>
  )
}
