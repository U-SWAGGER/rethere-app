import { useEffect, useState } from 'react';
import { ApiError } from '@/shared/api';
import { useAuth } from '@/entities/user';

const CHECK = 2_000;
const RETRY = 5_000;
// 서버는 20초마다 살아 있다고 알린다. 두 번 넘게 오지 않으면 끊긴 것이다
const SILENT = 50_000;

/**
 * 일행이 일정을 고치면 서버가 알려 준다. 무엇이 바뀌었는지는 오지 않으므로 reload로 다시 불러온다.
 * 연결될 때마다 불러와 끊긴 동안 바뀐 것을 놓치지 않는다. 끊긴 때에 불러오면 내보내졌는지 안다.
 *
 * 브라우저는 서버가 오류를 주면(다시 켜는 중) 더 연결하지 않고, 잠들었다 깨거나 와이파이가 바뀌면 끊긴 것을 모른다.
 * 그래서 직접 살펴보고 다시 연결한다.
 *
 * @returns 5초 넘게 끊겨 있는지
 */
export function useTripEvents(tripId: number, reload: () => Promise<void>) {
  const { openLogin } = useAuth();
  const [lost, setLost] = useState(false);

  useEffect(() => {
    let source: EventSource;
    let heard = 0;
    let down: number | undefined;
    // 마지막으로 불러오지 못했으면 그때의 시각
    let failed: number | undefined;

    const refresh = () =>
      void reload().then(
        () => (failed = undefined),
        (e) => {
          failed = Date.now();
          // 로그인이 풀렸으면 다시 연결해도 소용없다
          if (e instanceof ApiError && e.status === 401) {
            stop();
            openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
          }
        },
      );
    const alive = () => {
      heard = Date.now();
      down = undefined;
      setLost(false);
    };
    const news = () => {
      alive();
      refresh();
    };
    const connect = () => {
      source?.close();
      heard = Date.now();
      source = new EventSource(`/api/trips/${tripId}/events`);
      source.onopen = news;
      source.onmessage = news;
      source.addEventListener('alive', alive);
      source.onerror = () => {
        down ??= Date.now();
        refresh();
      };
    };
    const offline = () => {
      down ??= Date.now();
    };
    const check = () => {
      const now = Date.now();
      if (now - heard >= (source.readyState === EventSource.CLOSED ? RETRY : SILENT)) {
        down ??= now;
        connect();
      } else if (down === undefined && failed && now - failed >= RETRY) {
        failed = undefined;
        refresh();
      }
      setLost(down !== undefined && now - down >= RETRY);
    };
    const stop = () => {
      source.close();
      clearInterval(timer);
      window.removeEventListener('online', connect);
      window.removeEventListener('offline', offline);
    };

    connect();
    const timer = setInterval(check, CHECK);
    window.addEventListener('online', connect);
    window.addEventListener('offline', offline);
    return stop;
  }, [tripId, reload, openLogin]);

  return lost;
}
