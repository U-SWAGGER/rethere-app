import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { SharedPlace, SharedTrip as Shared } from '../api';
import { closedDaysText } from '../closedDays';
import CopyTrip from '../components/CopyTrip';
import TripRoute from '../components/TripRoute';
import { countDays, dayOf, monthDay, period, weekday } from '../dates';
import { distanceKm, hasSpot } from '../route';
import { stateText } from '../visitState';
import { AskToEdit } from '@/features/edit-request';
import NotFound from './NotFound';

// 보기 링크로 받은 여행. 로그인하지 않아도 본다. 누가 보냈는지는 응답에 없어서 적지 않는다
export default function SharedTrip() {
  const { key } = useParams();
  const [trip, setTrip] = useState<Shared>();
  const [error, setError] = useState<number>();

  useEffect(() => {
    let open = true;
    setTrip(undefined);
    setError(undefined);
    api<Shared>(`/api/shared/${encodeURIComponent(key!)}`).then(
      (t) => open && setTrip(t),
      (e) => open && setError(e instanceof ApiError ? e.status : 0),
    );
    return () => {
      open = false;
    };
  }, [key]);

  if (error === 404 || error === 400) return <NotFound />;
  if (error !== undefined)
    return (
      <p role="alert" className="wrap bad" style={{ paddingTop: '48px' }}>
        불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.
      </p>
    );
  if (!trip) return null;

  const days = Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) => i + 1);
  const undated = trip.places.filter((p) => p.day === null);
  const map = trip.places.some(hasSpot);

  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>{`${trip.title} | Re:There`}</title>
      <meta name="robots" content="noindex" />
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
          <p className="sub">공유받은 여행</p>
          <h1 className="h1" style={{ marginTop: '2px' }}>
            {trip.title}
          </h1>
          <p className="sub" style={{ marginTop: '6px' }}>
            {period(trip.startDate, trip.endDate)}, {trip.places.filter((p) => p.kind === 'PLACE').length}곳
          </p>
        </div>
        {/* 가져갈 촬영지가 없으면 빈 여행이 되므로 단추를 두지 않는다 */}
        {trip.places.some((p) => p.kind === 'PLACE' && p.visitState !== 'GONE') && <CopyTrip path={`/api/shared/${encodeURIComponent(key!)}`} />}
      </div>
      <AskToEdit shareKey={key!} />
      <div className={map ? 'split plg' : 'plg'} style={{ paddingTop: '36px' }}>
        <div>
          {days.map((day) => {
            const items = trip.places.filter((p) => p.day === day);
            const date = dayOf(trip.startDate, day);
            return (
              <section key={day} className="dy" aria-labelledby={`day-${day}`}>
                <div className="dyh">
                  <h2 className="h2" id={`day-${day}`} style={{ fontSize: '23px' }}>
                    {day}일
                  </h2>
                  <span className="sub" style={{ fontSize: '15px' }}>
                    {monthDay(date)} {weekday(date)}
                  </span>
                </div>
                {items.length ? (
                  <List items={items} />
                ) : (
                  <p className="sub" style={{ padding: '18px 0' }}>
                    아직 비어 있어요.
                  </p>
                )}
              </section>
            );
          })}
          {undated.length > 0 && (
            <section className="dy" aria-labelledby="day-none">
              <div className="dyh">
                <h2 className="h2" id="day-none" style={{ fontSize: '23px' }}>
                  날짜를 안 정한 곳
                </h2>
              </div>
              <List items={undated} />
            </section>
          )}
          <p className="cap">장소 상태는 지금 기준이에요. 여행을 만든 뒤에 바뀌었을 수 있어요.</p>
        </div>
        {map && <TripRoute places={trip.places} days={days} />}
      </div>
    </section>
  );
}

function List({ items }: { items: SharedPlace[] }) {
  return (
    <ol className="pl">
      {items.map((p, i) => {
        const next = items[i + 1];
        const gap = p.day !== null && next && hasSpot(p) && hasSpot(next) ? distanceKm(p, next) : 0;
        return (
          <li key={i} data-s={p.visitState === 'GONE' ? 'gone' : undefined}>
            <span className="tmm">{p.time ?? '미정'}</span>
            <div className="plb">
              <div className="plr">
                <div style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
                  {p.kind === 'PLACE' ? (
                    <>
                      <Link className="pln" to={`/places/${p.placeId}`}>
                        {p.name}
                      </Link>
                      <span className="cap" style={{ display: 'block' }}>
                        {stateText({ visitState: p.visitState!, access: p.access! })}
                      </span>
                      {p.memo && <p style={{ marginTop: '4px', fontSize: '15px' }}>{p.memo}</p>}
                      {p.closedDays && p.visitState !== 'GONE' && (
                        <span className="cap" style={{ display: 'block' }}>
                          쉬는 날: {closedDaysText(p.closedDays)}
                        </span>
                      )}
                    </>
                  ) : (
                    <>
                      <strong className="pln">{p.name}</strong>
                      <span className="cap" style={{ display: 'block' }}>
                        식사
                      </span>
                    </>
                  )}
                </div>
              </div>
              {gap >= 0.05 && (
                <p className="cap plgap">
                  {next.name}까지 직선거리 {gap.toFixed(1)}km
                </p>
              )}
            </div>
          </li>
        );
      })}
    </ol>
  );
}
