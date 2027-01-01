import { useEffect, useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Settlement, Trip } from '@/shared/api';

/** missing은 없거나 볼 수 없는 여행, blocked는 서버가 계산할 수 없는 정산이다 */
type Failure = 'missing' | 'blocked' | 'error';

/** 여행과 정산을 함께 불러온다 */
export function useSettlement(tripId: string) {
  const { openLogin } = useAuth();
  const [found, setFound] = useState<{ trip: Trip; settlement: Settlement }>();
  const [failure, setFailure] = useState<Failure>();
  const [tries, setTries] = useState(0);

  useEffect(() => {
    let old = false;
    setFailure(undefined);
    const base = `/api/trips/${encodeURIComponent(tripId)}`;
    Promise.all([api<Trip>(base), api<Settlement>(`${base}/settlement`)]).then(
      ([trip, settlement]) => !old && setFound({ trip, settlement }),
      (e) => {
        if (old) return;
        const status = e instanceof ApiError ? e.status : 0;
        if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
        // 없는 여행과 볼 수 없는 여행을 서버가 똑같이 404로 준다. 숫자가 아닌 주소는 400이다
        if (status === 400 || status === 404) setFailure('missing');
        else setFailure(status === 409 ? 'blocked' : 'error');
      },
    );
    return () => {
      old = true;
    };
    // openLogin은 로그인 상태가 바뀔 때마다 새로 만들어진다. 그때 다시 부르지 않는다
  }, [tripId, tries]);

  return { found, failure, retry: () => setTries((n) => n + 1) };
}
