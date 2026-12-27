import { useCallback, useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import { useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { TripDetail } from '../api';
import { useMember } from '../auth';
import NotFound from '../pages/NotFound';

// 주소의 여행을 불러와 children에 넘긴다. reload는 화면을 비우지 않고 다시 불러온다.
// 볼 수 없는 여행이면 "찾는 화면이 없어요"를 보여준다
export default function LoadTrip({
  children,
}: {
  children: (trip: TripDetail, reload: () => Promise<void>) => ReactNode;
}) {
  const { tripId } = useParams();
  const memberId = useMember()?.id;
  const [trip, setTrip] = useState<TripDetail>();
  const [error, setError] = useState<number>();

  useEffect(() => {
    if (memberId === undefined) return;
    let open = true;
    setTrip(undefined);
    setError(undefined);
    api<TripDetail>(`/api/trips/${tripId}`).then(
      (t) => open && setTrip(t),
      (e) => open && setError(e instanceof ApiError ? e.status : 0),
    );
    return () => {
      open = false;
    };
  }, [memberId, tripId]);

  const reload = useCallback(async () => setTrip(await api<TripDetail>(`/api/trips/${tripId}`)), [tripId]);

  // 없는 여행과 볼 수 없는 여행을 서버가 똑같이 404로 준다. 숫자가 아닌 주소는 400이다
  if (error === 404 || error === 400) return <NotFound />;
  if (error !== undefined)
    return (
      <p role="alert" className="wrap bad" style={{ paddingTop: '48px' }}>
        불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.
      </p>
    );
  return trip && children(trip, reload);
}
