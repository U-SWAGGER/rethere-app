import { useEffect, useState } from 'react';
import { api, ApiError } from '@/shared/api';
import type { SharedTrip } from '@/shared/api';

/** 보기 링크의 여행을 불러온다. path는 /api/shared/{키}다 */
export function useSharedTrip(path: string) {
  const [trip, setTrip] = useState<SharedTrip>();
  const [failure, setFailure] = useState<'missing' | 'error'>();
  const [tries, setTries] = useState(0);

  useEffect(() => {
    let old = false;
    setTrip(undefined);
    setFailure(undefined);
    api<SharedTrip>(path).then(
      (found) => !old && setTrip(found),
      (e) => !old && setFailure(e instanceof ApiError && [400, 404].includes(e.status) ? 'missing' : 'error'),
    );
    return () => {
      old = true;
    };
  }, [path, tries]);

  return { trip, failure, retry: () => setTries((n) => n + 1) };
}
