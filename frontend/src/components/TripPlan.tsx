import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { TripDetail, TripPlace } from '../api';
import { useAuth } from '../auth';
import { countDays, dayOf, monthDay, weekday } from '../dates';
import { distanceKm, hasSpot } from '../route';
import { stateText } from '../visitState';
import TripRoute from './TripRoute';

const KIND = { LODGING: '숙소', MEAL: '식사', ETC: '기타' } as const;
type Kind = keyof typeof KIND;
const NAME_MAX = 30;
const MEMO_MAX = 60;

// 여행 화면의 "일정". 날짜별로 보고, 촬영지가 아닌 것을 더한다. 고치기와 순서 바꾸기는 #26에서 더한다
export default function TripPlan({ trip, reload }: { trip: TripDetail; reload: () => Promise<void> }) {
  const { openLogin } = useAuth();
  const [adding, setAdding] = useState<number>();
  const [error, setError] = useState('');
  const [said, setSaid] = useState('');
  const busy = useRef(false);
  const closed = useRef<number>(undefined);

  // 적는 칸이 닫히면 키보드의 위치를 그날의 단추로 돌려놓는다
  useEffect(() => {
    if (adding !== undefined || closed.current === undefined) return;
    document.getElementById(`add-${closed.current}`)?.focus();
    closed.current = undefined;
  }, [adding]);

  const days = Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) => i + 1);
  const undated = trip.places.filter((p) => p.day === null);
  const gone = trip.places.filter((p) => p.visitState === 'GONE');

  const run = async (request: () => Promise<unknown>, done: string) => {
    if (busy.current) return false;
    busy.current = true;
    setError('');
    setSaid('');
    try {
      await request();
      await reload();
      setSaid(done);
      return true;
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setError('쓸 수 없는 글이나 날짜예요. 다시 확인해 주세요.');
      else if (status === 404) setError('그사이 지워졌거나 볼 수 없는 여행이에요.');
      else setError('저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
      return false;
    } finally {
      busy.current = false;
    }
  };

  const drop = (items: TripPlace[]) =>
    run(async () => {
      for (const { id } of items)
        await api(`/api/trips/${trip.id}/places/${id}`, 'DELETE').catch((e) => {
          // 다른 일행이 먼저 뺐으면 그대로 넘어간다
          if (!(e instanceof ApiError && e.status === 404)) throw e;
        });
    }, '일정에서 뺐어요.');

  const close = () => {
    closed.current = adding;
    setAdding(undefined);
  };

  const list = (items: TripPlace[]) => (
    <ol className="pl">
      {items.map((p, i) => (
        <Row key={p.id} item={p} next={items[i + 1]} onDrop={() => drop([p])} />
      ))}
    </ol>
  );

  return (
    <div className={trip.places.some(hasSpot) ? 'split plg' : 'plg'}>
      <div>
        {gone.length > 0 && (
          <div className="und" style={{ margin: '0 0 24px', padding: '12px 20px' }}>
            <span style={{ minWidth: '0' }}>
              <strong style={{ fontWeight: '700' }}>
                {gone.map((p) => p.name).join(', ')}
                {gone.length > 1 && ' 등'}, 지금은 없어진 촬영지예요
              </strong>
              <span style={{ display: 'block' }}>일정에서 빼고 가까운 곳을 넣어 보세요.</span>
            </span>
            <button type="button" className="txt" style={{ flex: 'none', fontSize: '15px' }} onClick={() => drop(gone)}>
              일정에서 빼기
            </button>
          </div>
        )}
        {error && (
          <p role="alert" className="bad" style={{ marginBottom: '20px' }}>
            {error}
          </p>
        )}
        <p role="status" className="sub" style={said ? { marginBottom: '20px' } : undefined}>
          {said}
        </p>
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
                list(items)
              ) : (
                <p className="sub" style={{ padding: '18px 0' }}>
                  아직 비어 있어요.
                </p>
              )}
              {adding === day ? (
                <AddForm
                  onClose={close}
                  onSave={async (body) => {
                    if (await run(() => api(`/api/trips/${trip.id}/places`, 'POST', { ...body, day }), '일정에 더했어요.'))
                      close();
                  }}
                />
              ) : (
                <button
                  type="button"
                  id={`add-${day}`}
                  className="btn sec2"
                  style={{ marginTop: '14px' }}
                  onClick={() => setAdding(day)}
                >
                  <svg
                    width="18"
                    height="18"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.8"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M12 5v14M5 12h14" />
                  </svg>
                  {day}일 일정 추가
                </button>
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
            {list(undated)}
          </section>
        )}
        <p className="cap">촬영지는 장소 화면의 "여행에 담기"로 담아요.</p>
      </div>
      {trip.places.some(hasSpot) && <TripRoute places={trip.places} days={days} />}
    </div>
  );
}

function Row({ item, next, onDrop }: { item: TripPlace; next?: TripPlace; onDrop: () => void }) {
  const gap = item.day !== null && next && hasSpot(item) && hasSpot(next) ? distanceKm(item, next) : 0;
  return (
    <li data-s={item.visitState === 'GONE' ? 'gone' : undefined}>
      <span className="tmm">{item.time ?? '미정'}</span>
      <div className="plb">
        <div className="plr">
          <div style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
            {item.hidden ? (
              <strong className="pln" style={{ color: 'var(--muted)' }}>
                볼 수 없는 장소
              </strong>
            ) : item.kind === 'PLACE' ? (
              <>
                <Link className="pln" to={`/places/${item.placeId}`}>
                  {item.name}
                </Link>
                <span className="cap" style={{ display: 'block' }}>
                  {stateText({ visitState: item.visitState!, access: item.access! })}
                </span>
              </>
            ) : (
              <>
                <strong className="pln">{item.name}</strong>
                <span className="cap" style={{ display: 'block' }}>
                  {KIND[item.kind]}
                </span>
              </>
            )}
            {item.memo && <p style={{ marginTop: '4px', fontSize: '15px' }}>{item.memo}</p>}
          </div>
          {item.hidden && (
            <button type="button" className="txt" style={{ flex: 'none' }} onClick={onDrop}>
              일정에서 빼기
            </button>
          )}
        </div>
        {gap >= 0.05 && (
          <p className="cap plgap">
            {next!.name}까지 직선거리 {gap.toFixed(1)}km
          </p>
        )}
      </div>
    </li>
  );
}

type NewItem = { name: string; kind: Kind; time: string | null; memo: string | null };

// 숙소나 식사처럼 촬영지가 아닌 것을 적는 칸
function AddForm({ onSave, onClose }: { onSave: (item: NewItem) => Promise<void>; onClose: () => void }) {
  const [name, setName] = useState('');
  const [kind, setKind] = useState<Kind>();
  const [time, setTime] = useState('');
  const [memo, setMemo] = useState('');
  const [error, setError] = useState('');

  const save = (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return setError('할 일이나 장소를 적어 주세요.');
    if (!kind) return setError('숙소, 식사, 기타 가운데 하나를 골라 주세요.');
    setError('');
    void onSave({ name, kind, time: time || null, memo: memo || null });
  };

  return (
    <form className="box paf" onSubmit={save} noValidate>
      <div className="paf1">
        <div>
          <label className="lab" htmlFor="pan">
            할 일이나 장소
          </label>
          <input
            id="pan"
            className="fld"
            maxLength={NAME_MAX}
            autoComplete="off"
            autoFocus
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="예: 점심"
          />
        </div>
        <div>
          <label className="lab" htmlFor="pat">
            시간 <span className="cap">선택</span>
          </label>
          <input id="pat" type="time" className="fld" value={time} onChange={(e) => setTime(e.target.value)} />
        </div>
      </div>
      <div role="group" aria-labelledby="pak">
        <span className="lab" id="pak">
          종류
        </span>
        <div className="chips">
          {(Object.keys(KIND) as Kind[]).map((k) => (
            <button key={k} type="button" className="chip" aria-pressed={k === kind} onClick={() => setKind(k)}>
              {KIND[k]}
            </button>
          ))}
        </div>
      </div>
      <div>
        <label className="lab" htmlFor="pam">
          메모 <span className="cap">선택</span>
        </label>
        <input
          id="pam"
          className="fld"
          maxLength={MEMO_MAX}
          autoComplete="off"
          value={memo}
          onChange={(e) => setMemo(e.target.value)}
          placeholder="예: 표 먼저 끊기"
        />
      </div>
      {error && (
        <p role="alert" className="bad">
          {error}
        </p>
      )}
      <div style={{ display: 'flex', gap: '8px' }}>
        <button className="btn sec2" type="submit">
          추가
        </button>
        <button className="txt" type="button" style={{ padding: '0 14px' }} onClick={onClose}>
          닫기
        </button>
      </div>
    </form>
  );
}
