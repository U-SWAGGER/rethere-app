import { useEffect, useState } from 'react';
import { api } from '@/shared/api';
import type { WorkDetail, WorkItem, WorkList, WorkPlace } from '@/shared/api';
import { PINNED_WORK, pickPlaces, pickWorks } from './homePicks';

export type HomeData = {
  works: WorkItem[];
  /** 작품이 모두 몇 편인지. 받지 못했으면 0이다 */
  total: number;
  /** 아래 장소들의 작품. 장소를 받지 못했으면 없다 */
  lead?: WorkDetail;
  places: WorkPlace[];
};

const PLACES = 4;
const detail = (id: number) => api<WorkDetail>(`/api/works/${id}`).catch(() => undefined);

// 로그인 전과 후의 첫 화면이 함께 쓴다. 받지 못한 칸은 화면에서 숨긴다. 그래서 오류 문구를 따로 두지 않는다
export function useHomeData(works: number): HomeData | undefined {
  const [data, setData] = useState<HomeData>();
  useEffect(() => {
    let old = false;
    (async () => {
      const [{ items: top, total }, pinned] = await Promise.all([
        api<WorkList>('/api/works?sort=places')
          .catch((): WorkList => ({ items: [], total: 0, pages: 0 })),
        detail(PINNED_WORK),
      ]);
      // 고정한 작품을 받지 못하면 촬영지가 가장 많은 다른 작품의 장소를 쓴다
      const other = top.find((w) => w.id !== PINNED_WORK);
      const lead = pinned ?? (other && (await detail(other.id)));
      if (!old) setData({ works: pickWorks(top, pinned, works), total, lead, places: pickPlaces(lead?.places ?? [], PLACES) });
    })();
    return () => {
      old = true;
    };
  }, [works]);
  return data;
}
