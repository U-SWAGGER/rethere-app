import { Link } from 'react-router';
import type { SavedPlace } from '@/entities/list';
import { area, PlaceStat } from '@/entities/place';
import styles from './Saved.module.css';

// 저장한 곳 하나. 저장한 뒤에 숨긴 곳은 번호만 와서 뺄 수만 있다
export default function SavedRow({ place: p, onList, onRemove }: { place: SavedPlace; onList: () => void; onRemove: () => void }) {
  const name = p.name ?? '볼 수 없는 장소';
  const about = [area(p.address), p.works.map((w) => w.title).join(', ')].filter(Boolean).join(' · ');
  return (
    <li>
      {p.name && p.visitState && p.access ? (
        <Link to={`/places/${p.placeId}`}>
          <strong>{name}</strong>
          {about && <span className={styles.about}>{about}</span>}
          <PlaceStat place={{ visitState: p.visitState, access: p.access, lastCheckedOn: p.lastCheckedOn }} />
        </Link>
      ) : (
        <strong>{name}</strong>
      )}
      <div className={styles.actions}>
        {p.name && (
          <button type="button" aria-label={`${name} 목록에 넣기`} onClick={onList}>
            목록에 넣기
          </button>
        )}
        <button type="button" aria-label={`${name} 저장 빼기`} onClick={onRemove}>
          저장 빼기
        </button>
      </div>
    </li>
  );
}
