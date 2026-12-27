import { Link } from 'react-router';
import LoadTrip from '../components/LoadTrip';
import TripCrumb from '../components/TripCrumb';
import { period } from '../dates';

// 여행 상세. 지금은 이름과 날짜만 있다. 일정, 정산, 메모, 일행이 붙을 틀은 #25에서 만든다
export default function Trip() {
  return (
    <LoadTrip>
      {(trip) => (
        <>
          <title>{`${trip.title} | Re:There`}</title>
          <meta name="robots" content="noindex" />
          <TripCrumb here={trip.title} />
          <section className="wrap">
            <div
              style={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '16px 24px',
              }}
            >
              <div>
                <h1 className="h1">{trip.title}</h1>
                <p className="sub" style={{ marginTop: '6px' }}>
                  {period(trip.startDate, trip.endDate)}
                </p>
              </div>
              <Link to={`/trips/${trip.id}/edit`} className="btn sec2">
                여행 고치기
              </Link>
            </div>
            <p className="sub" style={{ marginTop: '28px' }}>
              장소를 담는 화면은 아직 준비하고 있어요.
            </p>
          </section>
        </>
      )}
    </LoadTrip>
  );
}
