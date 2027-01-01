import type { Access, VisitState } from '@/shared/api';
import { checkedAgo } from '../lib/checkedAgo';
import { STATE_TONE, stateText } from '../lib/visitState';
import styles from './PlaceStat.module.css';

type Props = { place: { visitState: VisitState; access: Access; lastCheckedOn: string | null } };

// 장소의 상태와 마지막 확인일
export function PlaceStat({ place: p }: Props) {
  return (
    <span className={styles.stat}>
      <strong data-s={STATE_TONE[p.visitState]}>{stateText(p)}</strong>
      {p.lastCheckedOn && <span title={p.lastCheckedOn}>{checkedAgo(p.lastCheckedOn)}</span>}
    </span>
  );
}
