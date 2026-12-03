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
