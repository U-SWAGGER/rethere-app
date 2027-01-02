import { Link } from 'react-router';
import { useSaved } from '@/features/save-place';
import type { WorkDetail, WorkItem, WorkPlace } from '@/shared/api';
import styles from './Picks.module.css';
import SceneCard from './SceneCard';

/** 고정한 장소 네 곳. 영진해변이 맨 앞이다 (#252) */
export function PlaceCards({ places, work }: { places: WorkPlace[]; work: WorkDetail }) {
  const saved = useSaved();
  return (
    <ul className={styles.places}>
      {places.map((p, i) => (
        <li key={p.id}>
          <SceneCard place={p} work={work} no={i + 1} saved={saved} />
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
