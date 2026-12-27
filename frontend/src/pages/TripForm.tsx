import { useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import type { Trip } from '../api';
import { useAuth, useMember } from '../auth';
import DeleteTripDialog from '../components/DeleteTripDialog';
import LoadTrip from '../components/LoadTrip';
import TripCrumb from '../components/TripCrumb';
import { countDays } from '../dates';

const DAYS_MAX = 31;

export function TripEdit() {
  return <LoadTrip>{(trip) => <TripForm key={trip.id} trip={trip} />}</LoadTrip>;
}

// 여행 만들기와 고치기. trip이 있으면 고치기다
export default function TripForm({ trip }: { trip?: Trip }) {
  const me = useMember();
  const { openLogin } = useAuth();
  const navigate = useNavigate();
  const [title, setTitle] = useState(trip?.title ?? '');
  const [start, setStart] = useState(trip?.startDate ?? '');
  // 하루 여행은 비워 둔다. 채워 두면 가는 날만 바꿀 때 오는 날이 더 빨라진다
  const [end, setEnd] = useState(trip && trip.endDate !== trip.startDate ? trip.endDate : '');
  const [error, setError] = useState<{ field?: 'title' | 'start' | 'end'; text: string }>();
  const [saving, setSaving] = useState(false);
  const [asking, setAsking] = useState(false);

  if (!me) return null;

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (!title.trim()) return setError({ field: 'title', text: '여행 이름을 적어 주세요.' });
    if (!start) return setError({ field: 'start', text: '가는 날을 골라 주세요.' });
    if (end && end < start) return setError({ field: 'end', text: '오는 날이 가는 날보다 빨라요.' });
    if (end && countDays(start, end) > DAYS_MAX)
      return setError({ field: 'end', text: `여행은 ${DAYS_MAX}일까지 만들 수 있어요.` });
    setSaving(true);
    try {
      const body = { title, startDate: start, endDate: end || null };
      const saved = await (trip
        ? api<Trip>(`/api/trips/${trip.id}`, 'PATCH', body)
        : api<Trip>('/api/trips', 'POST', body));
      // 뒤로 가도 이 화면이 다시 나와 같은 여행을 또 만들지 않게 한다
      navigate(`/trips/${saved.id}`, { replace: true });
    } catch (e) {
      fail(e, trip ? '저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.' : '만들지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
  };

  const remove = async () => {
    setSaving(true);
    try {
      await api(`/api/trips/${trip!.id}`, 'DELETE');
      navigate('/records/trips', { replace: true });
    } catch (e) {
      fail(e, '지우지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
  };

  const fail = (e: unknown, text: string) => {
    setSaving(false);
    const status = e instanceof ApiError ? e.status : 0;
    if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
    else if (status === 400) setError({ text: '쓸 수 없는 이름이나 날짜예요. 다시 확인해 주세요.' });
    else if (status === 404) setError({ text: '그사이 지워졌거나 볼 수 없는 여행이에요.' });
    else setError({ text });
  };

  const change = (set: (value: string) => void) => (e: { target: { value: string } }) => {
    set(e.target.value);
    setError(undefined);
  };

  const name = trip ? '여행 고치기' : '새 여행';

  return (
    <>
      <title>{`${name} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <TripCrumb here={name} />
      <section className="wrap">
        <form className="form" onSubmit={save} noValidate>
          <h1 className="h1">{trip ? '여행 고치기' : '어떤 여행인가요?'}</h1>
          <p className="sub" style={{ margin: '10px 0 28px' }}>
            이름과 가는 날만 정하면 돼요. 장소는 나중에 담아도 돼요.
          </p>
          <div style={{ display: 'grid', gap: '20px' }}>
            <div>
              <label className="lab" htmlFor="title">
                여행 이름
              </label>
              <input
                id="title"
                className="fld"
                maxLength={20}
                autoComplete="off"
                aria-invalid={error?.field === 'title'}
                value={title}
                onChange={change(setTitle)}
                placeholder="예: 영월 주말 여행"
              />
            </div>
            <div className="xop">
              <div>
                <label className="lab" htmlFor="start">
                  가는 날
                </label>
                <input
                  id="start"
                  type="date"
                  className="fld"
                  aria-invalid={error?.field === 'start'}
                  value={start}
                  onChange={change(setStart)}
                />
              </div>
              <div>
                <label className="lab" htmlFor="end">
                  오는 날 <span className="cap">선택</span>
                </label>
                <input
                  id="end"
                  type="date"
                  className="fld"
                  aria-invalid={error?.field === 'end'}
                  min={start}
                  value={end}
                  onChange={change(setEnd)}
                />
              </div>
            </div>
            {error && (
              <p role="alert" className="bad">
                {error.text}
              </p>
            )}
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
              <button className="btn pri" type="submit" style={{ flex: '1' }} disabled={saving}>
                {trip ? '저장' : '여행 만들기'}
              </button>
              {trip?.owner && (
                <button className="btn sec2" type="button" disabled={saving} onClick={() => setAsking(true)}>
                  여행 지우기
                </button>
              )}
            </div>
          </div>
        </form>
        {asking && <DeleteTripDialog onDelete={remove} onClose={() => setAsking(false)} />}
      </section>
    </>
  );
}
