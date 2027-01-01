import { Link } from 'react-router';
import type { PlaceDetail } from '@/shared/api';
import { sourcesOf } from '../model/placeView';
import styles from './Side.module.css';

type Props = { works: PlaceDetail['works']; lastCheckedOn: string | null };

// 어떻게 확인했나요. 근거는 유형, 날짜, 링크로만 보여준다. 위치를 공개하지 않는 곳에는 그리지 않는다
export default function Evidence({ works, lastCheckedOn }: Props) {
  const sources = sourcesOf(works);
  return (
    <section id="pl-src" className={styles.card}>
      <h2>어떻게 확인했나요?</h2>
      {sources.length === 0 && <p>출처를 찾고 있어요.</p>}
      <ul className={styles.list}>
        {sources.map((s, i) => (
          <li key={i}>
            <small>{s.label}</small>
            <a href={s.url} target="_blank" rel="noopener noreferrer">
              {s.text}
            </a>
          </li>
        ))}
        {lastCheckedOn && (
          <li>
            <small>방문 상태 근거</small>
            방문 리뷰 · {lastCheckedOn}
          </li>
        )}
      </ul>
      <Link to="/rule">확인 기준 보기</Link>
    </section>
  );
}
