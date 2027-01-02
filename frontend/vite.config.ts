import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig(({ mode }) => ({
  plugins: [react()],
  // '@/'는 src를 가리킨다. 경로는 tsconfig.json에 한 번만 적는다
  resolve: { tsconfigPaths: true },
  // 키는 저장소 맨 위의 .env 한 곳에 둔다. VITE_로 시작하는 값만 화면에 들어간다
  envDir: '..',
  // 공유 이미지의 앞에 붙는 주소(index.html). 배포용 이미지를 만들 때만 받는다. 비우면 주소 없이 /assets/share.png가 된다
  define: { 'import.meta.env.VITE_SITE_URL': JSON.stringify(loadEnv(mode, '..', 'VITE_SITE_URL').VITE_SITE_URL ?? '') },
  // 화면과 API는 같은 주소를 쓴다. 개발할 때는 /api를 백엔드로 넘긴다
  // changeOrigin을 끄면 백엔드가 이 주소(5173)를 알아서, 카카오가 이리로 돌려보낸다
  server: { proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: false } } },
}));
