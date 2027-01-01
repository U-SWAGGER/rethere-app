import { Link } from 'react-router';
import type { WorkDetail, WorkItem, WorkPlace } from '@/shared/api';
import PlaceFrame from './PlaceFrame';
import styles from './Picks.module.css';

/** 고정한 장소의 둘째부터. 첫째는 첫 자리에 있다 */
export function PlaceCards({ places, work }: { places: WorkPlace[]; work: WorkDetail }) {
  return (
    <ul className={styles.places}>
      {places.map((p) => (
        <li key={p.id}>
          <PlaceFrame place={p} work={work} />
        </li>
      ))}
    </ul>
  );
}

/** 작품 카드. 포스터는 쓰지 않고 공개 연도를 보여준다. 연도를 모르면 물음표다 */
export function WorkCards({ works }: { works: WorkItem[] }) {
  return (
    <ul className={styles.works}>
      {works.map((w) => (
        <li key={w.id}>
          <Link to={`/works/${w.id}`}>
            <span className={styles.year} aria-hidden="true">
              {w.year ?? '?'}
            </span>
            <strong>{w.title}</strong>
            <span className={styles.sub}>
              <span>
                {w.type}
                {w.year && `, ${w.year}`}
              </span>
              <span>촬영지 {w.placeCount}곳</span>
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}
