import { Link } from 'react-router';
import { area, PlaceStat } from '@/entities/place';
import type { SearchPlace, WorkItem } from '@/shared/api';
import styles from './Rows.module.css';

// 작품 한 줄. 포스터는 쓰지 않고, 작품 카드처럼 공개 연도를 윤곽선으로 보여준다
export function WorkRow({ work: w }: { work: WorkItem }) {
  return (
    <li>
      <Link className={styles.row} to={`/works/${w.id}`}>
        <span className={styles.year} aria-hidden="true">
          {w.year ?? '?'}
        </span>
        <span className={styles.text}>
          <strong>{w.title}</strong>
          <span className={styles.sub}>
            {w.type}
            {w.year && `, ${w.year}`}
          </span>
        </span>
        <span className={styles.count}>촬영지 {w.placeCount}곳</span>
      </Link>
    </li>
  );
}

// 장소 한 줄. 촬영한 작품은 모두 적고(docs/11), 찾은 작품이 앞이다. 길면 두 줄에서 자른다
export function PlaceRow({ place: p }: { place: SearchPlace }) {
  const where = area(p.address);
  return (
    <li>
      <Link className={styles.row} to={`/places/${p.placeId}`}>
        <span className={styles.text}>
          <strong>{p.name}</strong>
          <span className={`${styles.sub} ${styles.two}`}>
            {where && `${where} · `}
            {p.works.map((w) => w.title).join(', ')}
          </span>
          <PlaceStat place={p} />
        </span>
      </Link>
    </li>
  );
}
