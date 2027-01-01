import { Link } from 'react-router';
import { ANSWERS, Stars } from '@/entities/review';
import type { MyReview } from '@/shared/api';
import { monthDay, weekday } from '@/shared/lib';
import styles from './Entry.module.css';

// 내가 쓴 리뷰 하나. 볼 수 없는 장소면 고치지 못하고 지우기만 한다
export default function Entry({ review: r, onDelete }: { review: MyReview; onDelete: () => void }) {
  const name = r.place?.name ?? '볼 수 없는 장소';
  // 같은 곳을 여러 번 다녀올 수 있어서 날짜도 읽어 준다
  const label = `${name} ${r.visitedOn.replaceAll('-', '.')} 리뷰`;
  const works = r.noWork ? '작품은 안 봤어요' : r.works.map((w) => w.title).join(', ');
  return (
    <article className={styles.entry}>
      <div className={styles.photo}>
        {r.photos.length ? (
          <a href={`/api/photos/${r.photos[0]}`} target="_blank" rel="noreferrer">
            <img src={`/api/photos/${r.photos[0]}`} alt={`${label} 사진`} loading="lazy" />
          </a>
        ) : (
          <span>사진 없음</span>
        )}
        {r.photos.length > 1 && <small>사진 {r.photos.length}장</small>}
      </div>
      <div className={styles.text}>
        <h3>{r.place ? <Link to={`/places/${r.place.placeId}`}>{name}</Link> : name}</h3>
        <p className={styles.when}>
          <Stars rating={r.rating} />
          <span>
            {monthDay(r.visitedOn)} {weekday(r.visitedOn)}
            {r.edited && ' · 수정됨'}
          </span>
        </p>
        {works && <p className={styles.works}>{works}</p>}
        {r.content && <p className={styles.content}>{r.content}</p>}
        {r.status && (
          <p className={styles.status}>
            {ANSWERS[r.status]}
            {r.statusNote && `: ${r.statusNote}`}
          </p>
        )}
        <div className={styles.actions}>
          {r.place && (
            <Link to={`/reviews/${r.id}/edit`} aria-label={`${label} 고치기`}>
              고치기
            </Link>
          )}
          <button type="button" onClick={onDelete} aria-label={`${label} 지우기`}>
            지우기
          </button>
        </div>
      </div>
    </article>
  );
}
