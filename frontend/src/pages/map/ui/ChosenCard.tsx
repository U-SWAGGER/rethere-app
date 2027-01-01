import { Link } from 'react-router';
import { PlaceStat } from '@/entities/place';
import type { MapPin } from '@/shared/api';
import { ButtonLink, Icon } from '@/shared/ui';
import styles from './ChosenCard.module.css';

// 지도에서 고른 장소. 작품은 서버가 5편까지 준다
export default function ChosenCard({ place: p, onClose }: { place: MapPin; onClose: () => void }) {
  return (
    <section className={styles.card} aria-label="고른 장소">
      <div className={styles.head}>
        <h2>{p.name}</h2>
        <button type="button" onClick={onClose} aria-label="닫기">
          <Icon name="x" size={20} />
        </button>
      </div>
      {p.address && <p>{p.address}</p>}
      <PlaceStat place={p} />
      <div className={styles.foot}>
        <ul aria-label="이곳에서 찍은 작품">
          {p.works.map((w) => (
            <li key={w.id}>
              <Link to={`/works/${w.id}`}>{w.title}</Link>
            </li>
          ))}
        </ul>
        <ButtonLink look="ink" to={`/places/${p.placeId}`} className={styles.go}>
          장소 보기
        </ButtonLink>
      </div>
    </section>
  );
}
