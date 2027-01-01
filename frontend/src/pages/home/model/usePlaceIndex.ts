import { useEffect, useState } from 'react';
import { pageQuery } from '@/entities/place';
import { api } from '@/shared/api';
import type { PlaceList } from '@/shared/api';

// 지역과 "방문 가능한 곳만"으로 고른 장소. 조건은 이 화면에만 두고, 지도로 가면 같은 조건을 주소에 넘긴다
export function usePlaceIndex() {
  const [region, setRegion] = useState('');
  const [open, setOpen] = useState(false);
  const [got, setGot] = useState<{ key: string; list: PlaceList }>();
  const [failed, setFailed] = useState(false);
  const key = pageQuery({ q: '', region, state: open ? 'OPEN' : '', work: '' });
  const query = key ? `?${key}` : '';

  useEffect(() => {
    let old = false;
    setFailed(false);
    api<PlaceList>(`/api/places${query}`)
      .then((list) => !old && setGot({ key, list }))
      .catch(() => !old && setFailed(true));
    return () => {
      old = true;
    };
  }, [key, query]);

  return {
    region,
    setRegion,
    open,
    setOpen,
    reset: () => {
      setRegion('');
      setOpen(false);
    },
    failed,
    regions: got?.list.regions,
    /** 지금 조건의 장소. 받는 중이면 없다 */
    items: got?.key === key ? got.list.items : undefined,
    mapLink: `/map${query}`,
  };
}
