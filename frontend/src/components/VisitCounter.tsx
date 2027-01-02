import { useEffect } from 'react';
import { useLocation, useSearchParams } from 'react-router';
import { api } from '../api';
import { useAuth } from '../auth';
import { rememberChannel } from '@/entities/user';
import { channelOf, screenOf } from '@/shared/config';

// 화면을 열 때마다 화면의 종류만 서버에 알린다. 회원은 동의한 사람만(#199), 로그인하지 않은 사람은 모두 알린다(#266).
// 누구의 것으로 셀지는 서버가 다시 본다. 거르기처럼 물음표 뒤만 바뀌는 것은 세지 않는다.
// 실패해도 화면을 쓰는 데는 상관없으므로 넘어간다
export default function VisitCounter() {
  const { me } = useAuth();
  const { pathname } = useLocation();
  const [params, setParams] = useSearchParams();
  const guest = me === null;
  const counted = guest || (!!me?.joined && me.usageConsent);
  useEffect(() => {
    if (me === undefined) return;
    const channel = guest ? channelOf(params.get('c')) : undefined;
    if (channel) rememberChannel(channel);
    // 꼬리표를 주소에서 지운다. 새로고침하거나 주소를 복사해 보내도 그 채널로 다시 세지 않는다
    if (params.has('c')) {
      setParams(
        (now) => {
          now.delete('c');
          return now;
        },
        { replace: true, preventScrollReset: true },
      );
    }
    const screen = screenOf(pathname);
    if (counted && screen) api('/api/visits', 'POST', { screen, channel }).catch(() => {});
  }, [me === undefined, counted, pathname]);
  return null;
}
