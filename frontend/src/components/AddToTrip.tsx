import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import type { PlaceDetail, Trip, Warning } from '../api';
import { useAuth } from '../auth';
import { countDays, dayOf, monthDay, period } from '../dates';
import VisitWarning from './VisitWarning';

const DAYS_MAX = 31;

// 장소 상세의 "여행에 담기". 담을 수 없는 곳에는 나오지 않는다. 서버도 다시 확인한다
export default function AddToTrip({ place }: { place: PlaceDetail }) {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  if (!place.addable || place.visitState === 'GONE') return null;

  const start = () => {
    if (me?.joined) setOpen(true);
    else if (me) navigate('/join');
    else openLogin();
  };
  return (
    <>
      <button type="button" className="pl-red" onClick={start}>
        여행에 담기 →
      </button>
      {open && <AddDialog place={place} onClose={() => setOpen(false)} />}
    </>
  );
}

function AddDialog({ place, onClose }: { place: PlaceDetail; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const { openLogin } = useAuth();
  const [trips, setTrips] = useState<Trip[]>();
  // 여행마다 고른 날. 비어 있으면 날짜를 나중에 정한다
  const [days, setDays] = useState<Record<number, string>>({});
  const [memo, setMemo] = useState('');
  const [title, setTitle] = useState('');
  const [start, setStart] = useState('');
  const [end, setEnd] = useState('');
  // 새 여행의 며칠째에 담을지. 비어 있으면 날짜를 나중에 정한다
  const [newDay, setNewDay] = useState('');
  const [added, setAdded] = useState<{ trip: Trip; day: number | null }>();
  const [asking, setAsking] = useState<{ trip: Trip; day: number | null; warnings: Warning[] }>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
    api<Trip[]>('/api/trips').then(setTrips, () => setError('여행을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'));
  }, []);

  const run = async (request: () => Promise<void>) => {
    if (busy) return;
    setBusy(true);
    setError('');
    setAdded(undefined);
    try {
      await request();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        ref.current?.close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else if (status === 400) setError('쓸 수 없는 이름이나 날짜예요. 다시 확인해 주세요.');
      else if (status === 404) setError('그사이 지워졌거나 볼 수 없는 여행이에요.');
      else if (status === 409) setError('지금은 담을 수 없는 장소예요.');
      else setError('담지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      setBusy(false);
    }
  };

  // 쉬는 날이나 사유지, 통제면 서버가 담지 않고 422를 준다. 물어보고 confirmed를 붙여 다시 보낸다
  const add = async (trip: Trip, day: number | null, confirmed = false) => {
    const body = { placeId: place.id, day, memo: memo || null, ...(confirmed && { confirmed }) };
    try {
      await api(`/api/trips/${trip.id}/places`, 'POST', body);
    } catch (e) {
      if (e instanceof ApiError && e.status === 422) return setAsking({ trip, day, warnings: e.warnings });
      throw e;
    }
    setTrips((list) => list?.map((t) => (t.id === trip.id ? { ...t, placeCount: t.placeCount + 1 } : t)));
    setAdded({ trip, day });
  };

  // 날짜를 바꾸면 고른 날이 다른 날짜가 되거나 없어지므로 다시 고르게 한다
  const changeDates = (from: string, to: string) => {
    setStart(from);
    setEnd(to);
    setNewDay('');
  };

  const length = start && end ? countDays(start, end) : 1;
  const canPickDay = length > 1 && length <= DAYS_MAX;

  const create = (e: FormEvent) => {
    e.preventDefault();
    setAdded(undefined);
    if (!title.trim()) return setError('여행 이름을 적어 주세요.');
    if (!start) return setError('가는 날을 골라 주세요.');
    if (end && end < start) return setError('오는 날이 가는 날보다 빨라요.');
    if (end && countDays(start, end) > DAYS_MAX) return setError(`여행은 ${DAYS_MAX}일까지 만들 수 있어요.`);
    // 하루 여행은 고를 날이 하나뿐이라 묻지 않는다
    const day = canPickDay ? Number(newDay) || null : 1;
    void run(async () => {
      const trip = await api<Trip>('/api/trips', 'POST', { title, startDate: start, endDate: end || null });
      // 담기에 실패해도 만든 여행은 목록에 보여서, 또 만들지 않고 다시 담을 수 있다
      setTrips((list) => [trip, ...(list ?? [])]);
      setTitle('');
      setStart('');
      setEnd('');
      setNewDay('');
      await add(trip, day);
    });
  };

  return (
    <>
      <dialog ref={ref} className="dlg" aria-label="일정에 담기" onClose={onClose}>
        <div
          style={{
            marginBottom: '12px',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'flex-start',
            gap: '12px',
          }}
        >
          <div style={{ minWidth: '0' }}>
            <h2 className="h2" style={{ fontSize: '23px' }}>
              일정에 담기
            </h2>
            <p className="sub">{place.name}</p>
          </div>
          <button
            type="button"
            className="ib"
            style={{ flex: 'none', margin: '-6px -8px 0 0' }}
            onClick={() => ref.current?.close()}
            aria-label="닫기"
          >
            <svg
              width="22"
              height="22"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M6 6l12 12M18 6 6 18" />
            </svg>
          </button>
        </div>
        <label className="lab" htmlFor="at-memo">
          메모 <span className="cap">선택. 보기 링크를 받은 사람에게도 보여요</span>
        </label>
        <input
          id="at-memo"
          className="fld"
          maxLength={60}
          autoComplete="off"
          value={memo}
          onChange={(e) => setMemo(e.target.value)}
          placeholder="예: 표 먼저 끊기"
        />
        <div role="status" style={{ marginTop: added ? '14px' : '0' }}>
          {added && (
            <p>
              {added.trip.title} {added.day ? `${added.day}일에` : '일정에'} 담았어요.{' '}
              <Link to={`/trips/${added.trip.id}`} style={{ textDecoration: 'underline' }}>
                여행 보기
              </Link>
            </p>
          )}
        </div>
        {error && (
          <p role="alert" className="bad" style={{ marginTop: '14px' }}>
            {error}
          </p>
        )}
        <div className="atl">
          {trips?.map((t) => (
            <div key={t.id} className="lrow" style={{ flexWrap: 'wrap' }}>
              <span style={{ flex: '1 1 150px', minWidth: '0', overflowWrap: 'anywhere' }}>
                <strong style={{ display: 'block', fontWeight: '700' }}>{t.title}</strong>
                <span className="cap">
                  {period(t.startDate, t.endDate)}, {t.placeCount}곳
                </span>
              </span>
              <select
                className="sel"
                aria-label={`${t.title}, 담을 날`}
                value={days[t.id] ?? ''}
                onChange={(e) => setDays({ ...days, [t.id]: e.target.value })}
              >
                <option value="">날짜는 나중에</option>
                <DayOptions start={t.startDate} count={countDays(t.startDate, t.endDate)} />
              </select>
              <button
                type="button"
                className="btn sec2"
                aria-label={`${t.title}에 담기`}
                aria-disabled={busy}
                onClick={() => run(() => add(t, days[t.id] ? Number(days[t.id]) : null))}
              >
                담기
              </button>
            </div>
          ))}
        </div>
        <form onSubmit={create} noValidate style={{ marginTop: '18px', display: 'grid', gap: '10px' }}>
          <strong style={{ fontWeight: '700' }}>새 여행을 만들어 담기</strong>
          <input
            className="fld"
            aria-label="새 여행 이름"
            placeholder="새 여행 이름"
            maxLength={20}
            autoComplete="off"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
          />
          <div className="xop">
            <div>
              <label className="lab" htmlFor="at-start">
                가는 날
              </label>
              <input id="at-start" type="date" className="fld" value={start} onChange={(e) => changeDates(e.target.value, end)} />
            </div>
            <div>
              <label className="lab" htmlFor="at-end">
                오는 날 <span className="cap">선택</span>
              </label>
              <input id="at-end" type="date" className="fld" value={end} onChange={(e) => changeDates(start, e.target.value)} />
            </div>
          </div>
          {canPickDay && (
            <div>
              <label className="lab" htmlFor="at-day">
                담을 날
              </label>
              <select
                id="at-day"
                className="sel"
                style={{ width: '100%' }}
                value={newDay}
                onChange={(e) => setNewDay(e.target.value)}
              >
                <option value="">날짜는 나중에</option>
                <DayOptions start={start} count={length} />
              </select>
            </div>
          )}
          <button className="btn pri" type="submit" aria-disabled={busy}>
            만들고 담기
          </button>
        </form>
      </dialog>
      {asking && (
        <VisitWarning
          name={place.name}
          warnings={asking.warnings}
          date={asking.day === null ? null : dayOf(asking.trip.startDate, asking.day)}
          closedDays={place.closedDays}
          access={place.status.access}
          onGo={() => run(() => add(asking.trip, asking.day, true))}
          onClose={() => setAsking(undefined)}
        />
      )}
    </>
  );
}

const DayOptions = ({ start, count }: { start: string; count: number }) =>
  Array.from({ length: count }, (_, i) => (
    <option key={i} value={i + 1}>
      {i + 1}일, {monthDay(dayOf(start, i + 1))}
    </option>
  ));
