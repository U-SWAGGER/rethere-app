import { useCallback, useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { useParams } from 'react-router';
import { useAuth, useMember } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { TripDetail } from '@/shared/api';
import { Button, NotFound, Notice } from '@/shared/ui';
import styles from './LoadTrip.module.css';

// 주소의 여행을 불러와 children에 넘긴다. reload는 화면을 비우지 않고 다시 불러온다.
// 볼 수 없는 여행이면 "찾는 화면이 없어요"를 보여준다
export default function LoadTrip({
  children,
}: {
  children: (trip: TripDetail, reload: () => Promise<void>) => ReactNode;
}) {
  const { tripId } = useParams();
  const memberId = useMember()?.id;
  const { openLogin } = useAuth();
  const [trip, setTrip] = useState<TripDetail>();
  const [error, setError] = useState<number>();
  const [tries, setTries] = useState(0);
  // 몇 번째로 부른 것인지. 일행이 고칠 때마다 다시 불러오므로, 먼저 부른 답이 늦게 와서 새 일정을 덮지 않게 한다
  const asked = useRef(0);
  const shown = useRef(0);

  const reload = useCallback(async () => {
    const turn = ++asked.current;
    try {
      const latest = await api<TripDetail>(`/api/trips/${tripId}`);
      if (turn < shown.current) return;
      shown.current = turn;
      setTrip(latest);
    } catch (e) {
      // 보고 있는 동안 내보내졌거나 여행이 지워졌다
      if (turn >= shown.current && e instanceof ApiError && e.status === 404) setError(404);
      throw e;
    }
  }, [tripId]);

  useEffect(() => {
    if (memberId === undefined) return;
    // 다른 여행을 열기 전에 부른 것은 버린다
    shown.current = asked.current + 1;
    setTrip(undefined);
    setError(undefined);
    const turn = shown.current;
    reload().catch((e) => {
      if (turn !== shown.current) return;
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      setError(status);
    });
    // openLogin은 로그인 상태가 바뀔 때마다 새로 만들어진다. 그때 다시 부르지 않는다
  }, [memberId, tripId, reload, tries]);

  // 없는 여행과 볼 수 없는 여행을 서버가 똑같이 404로 준다. 숫자가 아닌 주소는 400이다
  if (error === 404 || error === 400) return <NotFound />;
  if (error !== undefined)
    return (
      <div className={styles.failed}>
        <Notice alert title="여행을 불러오지 못했어요" action={<Button onClick={() => setTries((n) => n + 1)}>다시 불러오기</Button>}>
          잠시 뒤에 다시 시도해 주세요.
        </Notice>
      </div>
    );
  return trip && children(trip, reload);
}
