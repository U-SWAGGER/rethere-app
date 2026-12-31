import { useEffect, useState } from 'react';
import { api } from '../api';
import type { ParkingList } from '../api';
import { distanceText } from '@/shared/lib';
import { lotLink, parkingSearch } from '../mapLinks';

// 가까운 공영주차장. 없어도 칸을 숨기지 않는다 [결정, 2026-12-28]. 위치를 공개하지 않는 곳과 없어진 곳에서는 부르지 않는다
export default function Parking({ placeId, name }: { placeId: number; name: string }) {
  const [items, setItems] = useState<ParkingList['items'] | 'error'>();

  useEffect(() => {
    api<ParkingList>(`/api/places/${placeId}/parking`)
      .then((list) => setItems(list.items))
      .catch(() => setItems('error'));
  }, [placeId]);

  if (!items) return null;
  const found = items !== 'error' && items.length > 0;
  return (
    <section>
      <h2>가까운 주차장</h2>
      {found ? (
        <>
          <ul>
            {items.map((lot) => (
              <li key={lot.id}>
                <a href={lotLink(lot)} target="_blank" rel="noopener noreferrer" title={lot.address ?? undefined}>
                  {lot.name}
                </a>{' '}
                <i>/</i> 직선거리 {distanceText(lot.distanceMeters)}
              </li>
            ))}
          </ul>
          <p className="cap">
            공영주차장만 보여드려요. 전국주차장정보표준데이터 · {items[0].receivedOn} 받음
          </p>
        </>
      ) : (
        <>
          <p>
            {items === 'error' ? '주차장 정보를 불러오지 못했어요.' : '1km 안에서 공영주차장을 찾지 못했어요.'}
          </p>
          <a href={parkingSearch(name)} target="_blank" rel="noopener noreferrer">
            네이버 지도에서 주차장 찾기
          </a>
        </>
      )}
    </section>
  );
}
