// 날짜 표시용 함수. Intl.DateTimeFormat은 브라우저에 내장된 날짜 포맷 기능이다.

/** 예: "12월 3일 수요일" */
export function formatToday(date: Date = new Date()): string {
  return date.toLocaleDateString('ko-KR', { month: 'long', day: 'numeric', weekday: 'long' })
}

/** ISO 문자열 → "12.03" (월.일, 두 자리로 맞춤) */
export function formatMonthDot(iso: string): string {
  const date = new Date(iso)
  // getMonth()는 0부터 시작(1월 = 0)이라 +1. padStart(2, '0'): 한 자리면 앞에 0을 붙여 두 자리로
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${month}.${day}`
}

/** ISO 문자열 → "방금 전" / "5분 전" / "3시간 전" / "2일 전" / 일주일 넘으면 "12.03" */
export function formatRelative(iso: string, now: Date = new Date()): string {
  const minutes = Math.floor((now.getTime() - new Date(iso).getTime()) / 60_000)
  if (minutes < 1) return '방금 전'
  if (minutes < 60) return `${minutes}분 전`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours}시간 전`
  const days = Math.floor(hours / 24)
  if (days < 7) return `${days}일 전`
  return formatMonthDot(iso)
}
