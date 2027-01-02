import { Link } from 'react-router';
import { PlaceStat } from '@/entities/place';
import { ANSWERS } from '@/entities/review';
import { monthDay } from '@/shared/lib';
import type { WorkPlace } from '@/shared/api';
import { useRecent } from '../model/useRecent';
import Section from './Section';
import styles from './LastRecord.module.css';

// 휴대폰의 최근 기록. 가장 최근 것 하나와 그 장소의 지금 상태를 보여준다
export default function LastRecord({ places }: { places: WorkPlace[] }) {
  const last = useRecent(places)[0];
  const place = places.find((p) => p.id === last?.place.id);
  if (!last || !place) return null;
  const { review: r } = last;
  return (
    <Section title="최근 다녀온 기록">
      <Link to={`/places/${place.id}`} className={styles.last}>
        <span className={styles.photo} aria-hidden="true">
          {[...place.name][0]}
        </span>
        <span className={styles.text}>
          <span>
            <strong>{place.name}</strong>
            <PlaceStat place={place} />
          </span>
          <span className={styles.story}>{r.content ?? (r.status && ANSWERS[r.status])}</span>
          <small>{monthDay(r.visitedOn)} 방문</small>
        </span>
      </Link>
    </Section>
  );
}
