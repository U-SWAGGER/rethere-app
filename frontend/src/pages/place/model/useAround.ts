import { useEffect, useState } from 'react';
import { api } from '@/shared/api';
import type { NearbyList, ParkingList } from '@/shared/api';

/** 가까운 장소. 불러오지 못하면 비어 있다. 장소 정보를 보는 데 꼭 필요한 것은 아니다 */
export function useNearby(placeId: number) {
  const [items, setItems] = useState<NearbyList['items']>([]);
  useEffect(() => {
    api<NearbyList>(`/api/places/${placeId}/nearby`).then(
      (list) => setItems(list.items),
      () => {},
    );
  }, [placeId]);
  return items;
}

/** 가까운 공영주차장. 아직 모르면 undefined다 */
export function useParking(placeId: number) {
  const [items, setItems] = useState<ParkingList['items'] | 'error'>();
  useEffect(() => {
    api<ParkingList>(`/api/places/${placeId}/parking`).then(
      (list) => setItems(list.items),
      () => setItems('error'),
    );
  }, [placeId]);
  return items;
}
