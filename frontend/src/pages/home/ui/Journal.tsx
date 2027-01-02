import { Link } from 'react-router';
import { Icon } from '@/shared/ui';
import { Logo } from '@/widgets/layout';
import { SPARK } from '../model/spark';
import styles from './Journal.module.css';

// 여행 기록장 카드. 내 기록으로 간다. 즉석 사진 자리에는 사진 대신 사진기를 그린다
export default function Journal() {
  return (
    <Link to="/records" className={styles.card}>
      <span className={styles.page}>
        <span className={styles.title}>
          <span>
            <Logo />
            Travel Journal
          </span>
          <svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true">
            <path d={SPARK} fill="currentColor" />
          </svg>
        </span>
        <span className={styles.lines}>
          <span>다시 찾은 그곳,</span>
          <span>여전히 남은 장면을</span>
          <span>기록해보세요.</span>
        </span>
        <strong>
          기록하러 가기
          <Icon name="arrow-right" size={16} />
        </strong>
      </span>
      <span className={styles.photo} aria-hidden="true">
        <span>
          <Icon name="camera" size={34} stroke={1.3} />
        </span>
        <svg width="22" height="46" viewBox="0 0 22 46">
          <path d="M5 12v22a6 6 0 0 0 12 0V9a4.5 4.5 0 0 0-9 0v23a2 2 0 0 0 4 0V13" />
        </svg>
      </span>
    </Link>
  );
}
