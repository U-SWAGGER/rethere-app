import { Link } from 'react-router';
import type { WorkItem } from '@/shared/api';
import { Icon } from '@/shared/ui';
import styles from './WorkCard.module.css';

// 작품 카드. 포스터는 쓰지 않는다. 그림 자리를 정할 때까지 공개 연도를 윤곽선으로 보여주고, 연도를 모르면 물음표다.
// 카드 전체를 누를 수 있지만 링크는 제목 하나다
export function WorkCard({ work }: { work: WorkItem }) {
  return (
    <article className={styles.card}>
      <span className={styles.year} aria-hidden="true">
        {work.year ?? '?'}
      </span>
      <div className={styles.text}>
        <h2>
          <Link to={`/works/${work.id}`}>{work.title}</Link>
        </h2>
        <p>
          {work.type}
          {work.year && `, ${work.year}`}
        </p>
        <p className={styles.places}>
          <Icon name="map-pin" size={17} stroke={1.7} />
          촬영지 {work.placeCount}곳
        </p>
      </div>
    </article>
  );
}
