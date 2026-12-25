import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  // 화면과 API는 같은 주소를 쓴다. 개발할 때는 /api를 백엔드로 넘긴다
  server: { proxy: { '/api': 'http://localhost:8080' } },
});
