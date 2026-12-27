import type { TripDetail } from '../api';

// 여행 화면의 "일정". 날짜별 화면은 #25의 다음 PR에서 만든다
export default function TripPlan({ trip }: { trip: TripDetail }) {
  return (
    <p className="sub" style={{ marginTop: '28px' }}>
      {trip.places.length > 0 && `${trip.places.length}곳을 담았어요. `}날짜별로 보는 화면은 아직 준비하고 있어요.
    </p>
  );
}
