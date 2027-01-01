import { useEffect, useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { TripLog } from '@/shared/api';

/** 여행 기록을 불러온다. path는 /api/logs/{키}다 */
export function useTripLog(path: string) {
  const { me } = useAuth();
  const [log, setLog] = useState<TripLog>();
  const [failure, setFailure] = useState<'missing' | 'error'>();
  const [tries, setTries] = useState(0);
  const known = me !== undefined;

  // 내 기록이면 나에게만 보이는 안내가 함께 온다. 로그아웃하면 다시 읽는다
  useEffect(() => {
    if (!known) return;
    let old = false;
    setLog(undefined);
    setFailure(undefined);
    api<TripLog>(path).then(
      (found) => !old && setLog(found),
      (e) => !old && setFailure(e instanceof ApiError && [400, 404].includes(e.status) ? 'missing' : 'error'),
    );
    return () => {
      old = true;
    };
  }, [path, known, me?.id, tries]);

  return { log, failure, retry: () => setTries((n) => n + 1) };
}
