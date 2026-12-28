import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { RouterProvider } from 'react-router/dom';
import 'pretendard/dist/web/variable/pretendardvariable-dynamic-subset.css';
import '@fontsource/noto-serif-kr/500.css';
import './styles/site.css';
import { router } from './router';

// 백엔드가 검색엔진에 주려고 넣은 제목(PageController). 화면마다 제목을 새로 적으므로 지운다
document.querySelectorAll('head [data-first]').forEach((el) => el.remove());

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <RouterProvider router={router} />
  </StrictMode>,
);
