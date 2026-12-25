import { useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { Trip as TripData } from '../api';
import { useMember } from '../auth';
import TripCrumb from '../components/TripCrumb';
import { period } from '../dates';
import NotFound from './NotFound';

// 여행 상세. 지금은 이름과 날짜만 있다. 일정, 정산, 메모, 일행이 붙을 틀은 #25에서 만든다
export default function Trip() {
  const { tripId } = useParams();
  const memberId = useMember()?.id;
  const [trip, setTrip] = useState<TripData>();
  const [error, setError] = useState<number>();

  useEffect(() => {
    if (memberId === undefined) return;
    let open = true;
    setTrip(undefined);
    setError(undefined);
    api<TripData>(`/api/trips/${tripId}`).then(
      (t) => open && setTrip(t),
      (e) => open && setError(e instanceof ApiError ? e.status : 0),
    );
    return () => {
      open = false;
    };
  }, [memberId, tripId]);

  // 없는 여행과 볼 수 없는 여행을 서버가 똑같이 404로 준다. 숫자가 아닌 주소는 400이다
  if (error === 404 || error === 400) return <NotFound />;
  if (error !== undefined)
    return (
      <p role="alert" className="wrap bad" style={{ paddingTop: '48px' }}>
        불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.
      </p>
    );
  if (!trip) return null;

  return (
    <>
      <title>{`${trip.title} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <TripCrumb here={trip.title} />
      <section className="wrap">
        <h1 className="h1">{trip.title}</h1>
        <p className="sub" style={{ marginTop: '10px' }}>
          {period(trip.startDate, trip.endDate)}
        </p>
        <p className="sub" style={{ marginTop: '28px' }}>
          장소를 담는 화면은 아직 준비하고 있어요.
        </p>
      </section>
    </>
  );
}
