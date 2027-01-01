import { useEffect, useRef, useState } from 'react';
import { api } from '@/shared/api';
import type { PlaceReviews } from '@/shared/api';

const PAGE_SIZE = 10;

/** 장소의 리뷰를 10개씩 이어 붙인다. 위치를 공개하지 않는 곳에서는 부르지 않는다 */
export function useReviews(placeId: number) {
  const [data, setData] = useState<PlaceReviews>();
  const [page, setPage] = useState(1);
  const [failed, setFailed] = useState(false);
  const [busy, setBusy] = useState(false);
  const loading = useRef(false);

  const load = async (next: number) => {
    if (loading.current) return;
    loading.current = true;
    setBusy(true);
    setFailed(false);
    try {
      const got = await api<PlaceReviews>(`/api/places/${placeId}/reviews?page=${next}`);
      // 그사이 새 리뷰가 올라오면 앞에서 본 것이 다음 쪽에 또 온다
      setData((old) => ({
        ...got,
        items: [...(old?.items ?? []), ...got.items.filter((r) => !old?.items.some((o) => o.id === r.id))],
      }));
      setPage(next);
    } catch {
      setFailed(true);
    } finally {
      loading.current = false;
      setBusy(false);
    }
  };
  useEffect(() => void load(1), []);

  return {
    data,
    failed,
    busy,
    hasMore: !!data && page * PAGE_SIZE < data.total,
    loadMore: () => load(data ? page + 1 : 1),
  };
}
