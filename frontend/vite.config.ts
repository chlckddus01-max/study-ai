import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // 개발 서버 프록시: 브라우저가 /api/... 로 보낸 요청을 Vite가 대신 백엔드(8080)로 전달한다.
    // 브라우저 입장에서는 같은 출처(localhost:5173)로 요청하는 것이라 CORS 설정이 필요 없다.
    proxy: {
      '/api': {
        target: process.env.BACKEND_URL ?? 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
