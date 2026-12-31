import { useEffect } from 'react';
import { useLocation } from 'react-router';
import { api } from '../api';
import { useAuth } from '../auth';
import { screenOf } from '@/shared/config';

// 동의한 사람이 화면을 열 때마다 화면의 종류만 서버에 알린다(#199). 동의했는지는 서버가 다시 본다.
// 거르기처럼 물음표 뒤만 바뀌는 것은 세지 않는다. 실패해도 화면을 쓰는 데는 상관없으므로 넘어간다
export default function VisitCounter() {
  const { me } = useAuth();
  const { pathname } = useLocation();
  const agreed = !!me?.joined && me.usageConsent;
  useEffect(() => {
    const screen = screenOf(pathname);
    if (agreed && screen) api('/api/visits', 'POST', { screen }).catch(() => {});
  }, [agreed, pathname]);
  return null;
}
