import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  // 화면과 API는 같은 주소를 쓴다. 개발할 때는 /api를 백엔드로 넘긴다
  // changeOrigin을 끄면 백엔드가 이 주소(5173)를 알아서, 카카오가 이리로 돌려보낸다
  server: { proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: false } } },
});
