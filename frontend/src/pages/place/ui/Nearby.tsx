import { Link } from 'react-router';
import { stateText } from '@/entities/place';
import { distanceText } from '@/shared/lib';
import { Icon } from '@/shared/ui';
import { useNearby } from '../model/useAround';
import styles from './Side.module.css';

// 가까운 장소. 없으면 칸을 숨긴다
export default function Nearby({ placeId }: { placeId: number }) {
  const items = useNearby(placeId);
  if (items.length === 0) return null;
  return (
    <section className={styles.card}>
      <h2>가까운 장소</h2>
      <ul className={styles.near}>
        {items.map((p) => (
          <li key={p.id}>
            <Link to={`/places/${p.id}`}>
              <span>
                <b>{p.name}</b>
                <small>직선거리 {distanceText(p.distanceMeters)}</small>
                <small>{stateText(p)}</small>
              </span>
              <Icon name="chevron-right" size={18} stroke={1.6} />
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
