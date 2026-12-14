import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// 개발 서버(5173)가 API와 소셜 로그인 경로를 Spring(8080)으로 넘깁니다 (docs/API_SPEC.md "인증").
// 화면과 API가 같은 주소가 되어 Refresh Token 쿠키가 그대로 붙습니다.
// Host는 바꾸지 않습니다(changeOrigin: false). 문자열로만 적으면 Vite가 Host를 8080으로 바꿔,
// Spring이 Google 돌아오는 주소를 localhost:8080으로 만들고 콘솔에 등록한 localhost:5173과 어긋납니다.
const backend = { target: 'http://localhost:8080', changeOrigin: false }

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': path.resolve(import.meta.dirname, './src') },
  },
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': backend,
      '/oauth2': backend,
      '/login/oauth2': backend,
      '/dev': backend,
    },
  },
})
