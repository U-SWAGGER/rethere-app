import { Link } from 'react-router';
import { closedDaysText, stateText } from '@/entities/place';
import { hasSpot } from '@/entities/trip';
import type { SharedPlace } from '@/shared/api';
import { metersBetween } from '@/shared/lib';
import styles from './Stops.module.css';

// 하루에 갈 곳을 순서대로 보여준다. 보기만 해서 고치는 단추가 없다
export default function Stops({ items }: { items: SharedPlace[] }) {
  return (
    <ol className={styles.stops}>
      {items.map((p, i) => {
        const next = items[i + 1];
        // 날짜를 안 정한 곳은 가는 순서가 아니라서 거리를 적지 않는다
        const gap = p.day !== null && next && hasSpot(p) && hasSpot(next) ? metersBetween(p, next) / 1000 : 0;
        return (
          <li key={i}>
            <span className={styles.time}>{p.time ?? '미정'}</span>
            <div>
              {p.kind === 'PLACE' ? (
                <>
                  <Link to={`/places/${p.placeId}`}>{p.name}</Link>
                  <small>{stateText({ visitState: p.visitState!, access: p.access! })}</small>
                  {p.memo && <p>{p.memo}</p>}
                  {p.closedDays && p.visitState !== 'GONE' && <small>쉬는 날: {closedDaysText(p.closedDays)}</small>}
                </>
              ) : (
                <>
                  <strong>{p.name}</strong>
                  <small>식사</small>
                </>
              )}
              {gap >= 0.05 && (
                <small className={styles.gap}>
                  {next.name}까지 직선거리 {gap.toFixed(1)}km
                </small>
              )}
            </div>
          </li>
        );
      })}
    </ol>
  );
}
