import { useEffect, useState } from 'react';
import { api } from '@/shared/api';
import type { PlaceReviews, WorkPlace } from '@/shared/api';
import { pickRecent } from './recent';
import type { Recent } from './recent';

// 추천 촬영지에 남긴 최근 기록. 전체의 최근 기록을 주는 API가 없어서 장소마다 받아 모은다 (#380).
// shortcut: 추천 촬영지 네 곳의 기록만 나온다, 모든 장소로 넓히려면 백엔드에 최근 기록 API를 만든다
export function useRecent(places: WorkPlace[]): Recent[] {
  const [list, setList] = useState<Recent[]>([]);
  useEffect(() => {
    let old = false;
    Promise.all(
      places.map((place) =>
        api<PlaceReviews>(`/api/places/${place.id}/reviews`)
          .then(({ items }) => ({ place, items }))
          .catch(() => ({ place, items: [] })),
      ),
    ).then((got) => !old && setList(pickRecent(got, 3)));
    return () => {
      old = true;
    };
  }, [places]);
  return list;
}
