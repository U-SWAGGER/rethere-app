import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api';
import type { NearbyList } from '../api';
import { distanceText } from '@/shared/lib';
import { stateText } from '../visitState';

// 가까운 장소. 없거나 불러오지 못하면 칸을 숨긴다. 장소 정보를 보는 데 꼭 필요한 것은 아니다
export default function Nearby({ placeId }: { placeId: number }) {
  const [items, setItems] = useState<NearbyList['items']>([]);

  useEffect(() => {
    api<NearbyList>(`/api/places/${placeId}/nearby`)
      .then((list) => setItems(list.items))
      .catch(() => {});
  }, [placeId]);

  if (items.length === 0) return null;
  return (
    <section className="pl-sec pl-next">
      <h2>다음 장소로</h2>
      <p>가까운 장소 함께 보기</p>
      <ul className="pl-cards">
        {items.map((p) => (
          <li key={p.id}>
            <Link to={`/places/${p.id}`}>
              <b>{p.name}</b>
              <small>직선거리 {distanceText(p.distanceMeters)}</small>
              <small>{stateText(p)}</small>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
