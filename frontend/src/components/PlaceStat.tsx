import type { Access, VisitState } from '../api';
import { checkedAgo } from '../checkedAgo';
import { STATE_TONE, stateText } from '../visitState';

type Props = { place: { visitState: VisitState; access: Access; lastCheckedOn: string | null } };

// 장소의 상태와 마지막 확인일. 지도의 목록과 찾기 결과가 함께 쓴다
export default function PlaceStat({ place: p }: Props) {
  return (
    <span className="pl-stat">
      <strong data-s={STATE_TONE[p.visitState]}>{stateText(p)}</strong>
      {p.lastCheckedOn && <span title={p.lastCheckedOn}>{checkedAgo(p.lastCheckedOn)}</span>}
    </span>
  );
}
