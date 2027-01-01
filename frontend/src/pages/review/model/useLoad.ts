import { useEffect, useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { MyReview, PlaceDetail } from '@/shared/api';

/** 쓸 장소를 불러온다. 고칠 때는 내 리뷰에서 먼저 찾는다. 지웠거나 내 것이 아니거나 장소를 숨겼으면 missing이다 */
export function useLoad({ placeId, reviewId }: { placeId?: string; reviewId?: string }) {
  const { openLogin } = useAuth();
  const [found, setFound] = useState<{ place: PlaceDetail; review?: MyReview }>();
  const [failure, setFailure] = useState<'missing' | 'error'>();
  const [tries, setTries] = useState(0);

  useEffect(() => {
    let old = false;
    setFailure(undefined);
    const load = async () => {
      const review = reviewId
        ? (await api<MyReview[]>('/api/me/reviews')).find((r) => String(r.id) === reviewId)
        : undefined;
      if (reviewId && !review?.place) return undefined;
      const place = await api<PlaceDetail>(`/api/places/${encodeURIComponent(review?.place?.placeId ?? placeId!)}`);
      return { place, review };
    };
    load().then(
      (got) => {
        if (old) return;
        if (got) setFound(got);
        else setFailure('missing');
      },
      (e) => {
        if (old) return;
        const status = e instanceof ApiError ? e.status : 0;
        if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
        // 번호가 아닌 주소는 400이다. 없는 장소와 똑같이 다룬다
        setFailure(status === 400 || status === 404 ? 'missing' : 'error');
      },
    );
    return () => {
      old = true;
    };
    // openLogin은 로그인 상태가 바뀔 때마다 새로 만들어진다. 그때 다시 부르지 않는다
  }, [placeId, reviewId, tries]);

  return { found, failure, retry: () => setTries((n) => n + 1) };
}
