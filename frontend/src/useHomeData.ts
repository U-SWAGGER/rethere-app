import { useEffect, useState } from 'react';
import { api } from './api';
import type { PlaceItem, PlaceList, WorkItem, WorkList } from './api';
import { pickPlaces, pickWorks } from './homePicks';

export type HomeData = {
  /** 촬영지가 많은 작품. 받지 못했으면 빈 목록이다 */
  works: WorkItem[];
  /** 첫 작품의 장소에서 고른 곳. 받지 못했으면 빈 목록이다 */
  places: PlaceItem[];
};

// 랜딩과 홈이 함께 쓴다. 받지 못한 칸은 화면에서 숨긴다. 그래서 오류 문구를 따로 두지 않는다
export function useHomeData(works: number, places: number): HomeData | undefined {
  const [data, setData] = useState<HomeData>();
  useEffect(() => {
    let old = false;
    (async () => {
      const top = await api<WorkList>('/api/works?sort=places')
        .then((list) => pickWorks(list.items, works))
        .catch(() => []);
      const first = top[0];
      const spots = first
        ? await api<PlaceList>(`/api/places?workId=${first.id}`)
            .then((list) => pickPlaces(list.items, places))
            .catch(() => [])
        : [];
      if (!old) setData({ works: top, places: spots });
    })();
    return () => {
      old = true;
    };
  }, [works, places]);
  return data;
}
