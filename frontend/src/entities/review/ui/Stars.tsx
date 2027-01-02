import { Icon } from '@/shared/ui';
import styles from './Stars.module.css';

// 리뷰의 별점. 고르는 별은 pages/review에 있다
export function Stars({ rating }: { rating: number }) {
  return (
    <span className={styles.stars} role="img" aria-label={`5점 중 ${rating}점`}>
      {[1, 2, 3, 4, 5].map((n) => (
        <i key={n} data-on={n <= rating}>
          <Icon name="star" size={16} stroke={1.5} />
        </i>
      ))}
    </span>
  );
}
