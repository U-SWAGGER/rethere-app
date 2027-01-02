import { Link } from 'react-router';
import type { PlaceDetail } from '@/shared/api';
import styles from './Works.module.css';

// 이곳에서 찍은 작품. 장면 설명은 접어 둔다
export default function Works({ works }: { works: PlaceDetail['works'] }) {
  return (
    <section>
      <div className={styles.head}>
        <h2>이곳에서 찍은 작품</h2>
        {works.length > 0 && <span>{works.length}편</span>}
      </div>
      {works.map((w) => (
        <article key={w.id} className={styles.work}>
          {/* 그림 자리를 정할 때까지 작품 목록처럼 공개 연도를 윤곽선으로 보여준다 */}
          <span className={styles.year} aria-hidden="true">
            {w.year ?? '?'}
          </span>
          <div>
            <h3>
              <Link to={`/works/${w.id}`}>{w.title}</Link>
            </h3>
            {(w.type || w.year) && <small>{[w.type, w.year].filter(Boolean).join(' · ')}</small>}
            {w.notice && <p>{w.notice}</p>}
            {w.scenes.length > 0 && (
              <details>
                <summary>이 장면 보기</summary>
                {w.scenes.map((s, i) => (
                  <p key={i}>{s}</p>
                ))}
              </details>
            )}
          </div>
        </article>
      ))}
    </section>
  );
}
