// 날짜 표시용 함수. Intl.DateTimeFormat은 브라우저에 내장된 날짜 포맷 기능이다.

/** 예: "12월 3일 수요일" */
export function formatToday(date: Date = new Date()): string {
  return date.toLocaleDateString('ko-KR', { month: 'long', day: 'numeric', weekday: 'long' })
}

/** ISO 문자열 → "12월 2일" */
export function formatMonthDay(iso: string): string {
  return new Date(iso).toLocaleDateString('ko-KR', { month: 'long', day: 'numeric' })
}
