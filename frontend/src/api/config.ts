// 백엔드 API 주소를 한 곳에서 만든다.
//
// import.meta.env.VITE_API_BASE_URL: Vite가 "빌드할 때" 환경변수 값을 코드에 끼워 넣는다.
//  - Vite는 이름이 VITE_로 시작하는 환경변수만 브라우저 코드에 넣어 준다 (비밀값이 실수로 새지 않게)
//  - 그래서 여기에는 공개돼도 되는 값(주소)만 넣는다. API 키 같은 비밀값은 절대 VITE_로 만들지 않기
//
// 로컬 개발: 값이 없음 → "/api/..." 그대로 → Vite 개발 서버 프록시가 백엔드(8080)로 전달 (지금과 같음)
// 배포(Vercel): VITE_API_BASE_URL=https://study-ai-backend.onrender.com → "https://...onrender.com/api/..."
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '') // 끝의 "/" 제거

export function apiUrl(path: string): string {
  return `${API_BASE_URL}${path}`
}
