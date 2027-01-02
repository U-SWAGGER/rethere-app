import { useEffect, useState } from 'react';
import { api } from '@/shared/api';
import type { PlaceDetail } from '@/shared/api';
import type { PamphletPlace } from './pamphlet';

const SCENE_MAX = 36;

export type Works = Map<number, { title: string; scene?: string }>;

/** 소개할 장소의 작품 이름과 장면 설명. 다 읽기 전에는 undefined다. 못 읽은 곳은 장소 이름만 나온다 */
export function useWorks(places: PamphletPlace[] | undefined) {
  const [works, setWorks] = useState<Works>();
  const ids = places && [...new Set(places.map((p) => p.placeId))].join();

  useEffect(() => {
    if (ids === undefined) return;
    let open = true;
    Promise.allSettled((ids ? ids.split(',') : []).map((id) => api<PlaceDetail>(`/api/places/${id}`))).then((got) => {
      if (!open) return;
      const found: Works = new Map();
      for (const g of got) {
        const work = g.status === 'fulfilled' && g.value.works[0];
        if (work) found.set(g.value.id, { title: work.title, scene: work.scenes.find((s) => s.length <= SCENE_MAX) });
      }
      setWorks(found);
    });
    return () => {
      open = false;
    };
  }, [ids]);

  return works;
}
