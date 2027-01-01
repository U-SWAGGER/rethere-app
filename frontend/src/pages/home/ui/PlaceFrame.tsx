import { Link } from 'react-router';
import { area, PlaceStat } from '@/entities/place';
import type { WorkDetail, WorkPlace } from '@/shared/api';
import { Icon } from '@/shared/ui';
import styles from './PlaceFrame.module.css';

type Props = { place: WorkPlace; work: WorkDetail; big?: boolean };

// 필름 한 칸처럼 보이는 장소. 사진은 쓰지 않는다. 큰 칸은 작품의 공개 연도를, 작은 칸은 장소 이름을 필름 안에 크게 적는다.
// 전체를 누를 수 있지만 링크는 이름 하나다
export default function PlaceFrame({ place: p, work, big }: Props) {
  const where = area(p.address);
  const link = <Link to={`/places/${p.id}`}>{p.name}</Link>;
  return (
    <article className={styles.frame} data-big={big}>
      <div className={styles.film}>
        <span className={styles.work}>
          {work.type} ‘{work.title}’
        </span>
        {big ? (
          <span className={styles.year} aria-hidden="true">
            {work.year ?? '?'}
          </span>
        ) : (
          <h3>{link}</h3>
        )}
      </div>
      <div className={styles.text}>
        {big && <h2>{link}</h2>}
        {where && (
          <p>
            <Icon name="map-pin" size={17} stroke={1.7} />
            {where}
          </p>
        )}
        <PlaceStat place={p} />
      </div>
    </article>
  );
}
