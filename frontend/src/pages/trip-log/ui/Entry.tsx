import { Link } from 'react-router';
import { area } from '@/entities/place';
import { ANSWERS, Photos, Stars, TAGS } from '@/entities/review';
import type { TripLog } from '@/shared/api';
import { monthDay, weekday } from '@/shared/lib';
import styles from './Entry.module.css';

// 다녀온 곳 하나. 사진이 있으면 첫 장을 크게 둔다
export default function Entry({ review: r }: { review: TripLog['reviews'][number] }) {
  const where = [area(r.address), r.works.join(', ')].filter(Boolean).join(' · ');
  const said = [...r.tags.map((t) => TAGS[t]), r.edited && '수정됨'].filter(Boolean).join(' · ');
  const photo = r.photos[0];
  return (
    <article className={styles.entry} data-photo={photo !== undefined}>
      {photo !== undefined && (
        <a className={styles.photo} href={`/api/photos/${photo}`} target="_blank" rel="noreferrer">
          <img src={`/api/photos/${photo}`} alt={`${r.name} 사진 1`} loading="lazy" />
        </a>
      )}
      <div className={styles.text}>
        <h2>
          <Link to={`/places/${r.placeId}`}>{r.name}</Link>
        </h2>
        <p className={styles.when}>
          <Stars rating={r.rating} />
          <span>
            {r.visitedOn.slice(0, 4)}년 {monthDay(r.visitedOn)} {weekday(r.visitedOn)}
          </span>
        </p>
        {where && <p className={styles.small}>{where}</p>}
        {r.content && <p className={styles.content}>{r.content}</p>}
        {(r.then || r.status) && (
          <dl className={styles.then}>
            {r.then && (
              <div data-then>
                <dt>{r.then.year && `${r.then.year}년 `}그때</dt>
                <dd>{r.then.text}</dd>
              </div>
            )}
            {r.status && (
              <div>
                <dt>지금</dt>
                <dd>{ANSWERS[r.status]}</dd>
              </div>
            )}
          </dl>
        )}
        {said && <p className={styles.small}>{said}</p>}
        <Photos ids={r.photos} name={r.name} from={1} />
      </div>
    </article>
  );
}
