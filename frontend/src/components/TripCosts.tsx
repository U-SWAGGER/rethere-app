import { Link } from 'react-router';
import type { TripDetail } from '../api';

// 여행 화면의 "정산과 메시지". 지출(#44)과 메시지(#47)를 여기에 붙인다
export default function TripCosts({ trip }: { trip: TripDetail }) {
  return (
    <div style={{ marginTop: '28px' }}>
      <p className="sub">지출을 적는 화면은 아직 준비하고 있어요.</p>
      <Link to={`/trips/${trip.id}/settlement`} className="btn sec2" style={{ marginTop: '14px' }}>
        정산 보기
      </Link>
    </div>
  );
}
