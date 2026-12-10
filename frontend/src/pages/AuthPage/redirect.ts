// ProtectedRoute가 넘겨준 "원래 가려던 주소"(location.state.from). 없으면 메인으로
export function redirectTarget(state: unknown): string {
  const from = (state as { from?: string } | null)?.from
  // "//다른사이트"처럼 바깥 주소로 튕기지 않도록 우리 사이트 경로("/"로 시작)만 허용
  return from && from.startsWith('/') && !from.startsWith('//') ? from : '/'
}
