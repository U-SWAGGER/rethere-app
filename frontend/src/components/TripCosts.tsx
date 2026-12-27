import type { TripDetail } from '../api';
import TripExpenses from './TripExpenses';

// 여행 화면의 "정산과 메시지". 메시지(#47)를 여기에 붙인다
export default function TripCosts({ trip }: { trip: TripDetail }) {
  return (
    <div className="tpg">
      <TripExpenses key={trip.id} tripId={trip.id} />
    </div>
  );
}
