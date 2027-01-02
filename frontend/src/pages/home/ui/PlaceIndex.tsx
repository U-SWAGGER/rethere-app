import { useEffect, useState } from 'react';
import { api } from '@/shared/api';
import type { PlaceItem, PlaceList, WorkPlace } from '@/shared/api';
import { useRecent } from '../model/useRecent';
import FilmMap from './FilmMap';
import styles from './PlaceIndex.module.css';
import RecentRecords from './RecentRecords';
import Section from './Section';

// 그림 지도와 그 옆의 최근 기록. 지역과 상태로 고르는 것은 지도 화면에서 한다
export default function PlaceIndex({ places }: { places: WorkPlace[] }) {
  const recent = useRecent(places);
  const [items, setItems] = useState<PlaceItem[]>();
  useEffect(() => {
    let old = false;
    api<PlaceList>('/api/places')
      .then((list) => !old && setItems(list.items))
      // 받지 못하면 칸을 숨긴다
      .catch(() => {});
    return () => {
      old = true;
    };
  }, []);

  return (
    <div className={styles.row} data-two={!!items && recent.length > 0}>
      {items && (
        <Section title="지도에서 찾기" to="/map" more="지도 열기">
          <FilmMap items={items} spot={places[0]} />
        </Section>
      )}
      {recent.length > 0 && <RecentRecords list={recent} />}
    </div>
  );
}
