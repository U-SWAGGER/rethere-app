import { useEffect, useState } from 'react';
import { api, ApiError } from '@/shared/api';
import type { PlaceDetail } from '@/shared/api';

/** 장소 하나를 불러온다 */
export function usePlace(placeId: string) {
  const [place, setPlace] = useState<PlaceDetail>();
  const [failure, setFailure] = useState<'missing' | 'error'>();
  const [tries, setTries] = useState(0);

  useEffect(() => {
    let old = false;
    setFailure(undefined);
    api<PlaceDetail>(`/api/places/${encodeURIComponent(placeId)}`)
      .then((found) => !old && setPlace(found))
      // 번호가 아닌 주소는 400이다. 없는 장소와 똑같이 다룬다
      .catch((e) => !old && setFailure(e instanceof ApiError && [400, 404].includes(e.status) ? 'missing' : 'error'));
    return () => {
      old = true;
    };
  }, [placeId, tries]);

  return { place, failure, retry: () => setTries((n) => n + 1) };
}
