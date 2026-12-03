/// <reference types="vite/client" />

// import.meta.env에 어떤 값이 있는지 TypeScript에 알려 준다 → 오타를 내면 빨간 줄로 알려 줌
interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string // 배포 시 백엔드 주소. 로컬에서는 비워 둔다
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
