import { Link } from 'react-router';
import { ANSWERS, Stars } from '@/entities/review';
import { monthDay } from '@/shared/lib';
import type { Recent } from '../model/recent';
import styles from './RecentRecords.module.css';

// 다녀온 사람들의 최근 기록. 사진 자리에는 이름의 첫 글자를 둔다
export default function RecentRecords({ list }: { list: Recent[] }) {
  return (
    <section className={styles.side}>
      {/* 붙인 테이프 */}
      <svg className={styles.tape} width="104" height="78" viewBox="0 0 104 78" aria-hidden="true">
        <path d="M6 36 104 2V22L12 55 8 50 11 46 5 42Z" />
        <path d="M20 58 104 28V46L28 74 23 69 27 65 19 63Z" />
        <path d="M20 38 104 9M36 62 104 38" />
      </svg>
      <h2>다녀온 사람들의 최근 기록</h2>
      <ul>
        {list.map(({ place, review: r }) => (
          <li key={r.id}>
            <Link to={`/places/${place.id}`}>
              <span className={styles.photo} aria-hidden="true">
                {[...place.name][0]}
              </span>
              <span className={styles.text}>
                <strong>{place.name}</strong>
                <span className={styles.when}>
                  <Stars rating={r.rating} />
                  {monthDay(r.visitedOn)} 방문
                </span>
                <span className={styles.story}>{r.content ?? (r.status && ANSWERS[r.status])}</span>
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
