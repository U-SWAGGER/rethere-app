import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { api } from '@/shared/api';
import type { TripMember } from '@/shared/api';
import LinkMyselfDialog from './LinkMyselfDialog';

// 초대를 막 수락하고 온 사람에게 자기 이름이 있는지 한 번 묻는다. 지나치면 "일행과 메모"에서 다시 할 수 있다
export default function JustJoined({ tripId, onDone }: { tripId: number; onDone: () => void }) {
  const location = useLocation();
  const navigate = useNavigate();
  const joined = location.state?.joined === true;
  const [members, setMembers] = useState<TripMember[]>();

  useEffect(() => {
    // 불러오지 못하면 묻지 않는다
    if (joined) api<TripMember[]>(`/api/trips/${tripId}/members`).then(setMembers, () => {});
  }, [joined, tripId]);

  const me = members?.find((m) => m.me);
  const names = members?.filter((m) => m.status === 'NAME_ONLY' && m.inSettlement) ?? [];
  if (!joined || !me || me.owner || me.linkToId || !names.length) return null;
  return (
    <LinkMyselfDialog
      tripId={tripId}
      me={me}
      names={names}
      onDone={onDone}
      // 새로고침하거나 뒤로 왔을 때 다시 묻지 않는다
      onClose={() => navigate(location.pathname + location.search, { replace: true, state: null })}
    />
  );
}
