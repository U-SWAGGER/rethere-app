import { useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { api, ApiError } from '../api';
import type { Trip } from '../api';
import { useAuth, useMember } from '../auth';
import TripCrumb from '../components/TripCrumb';
import { countDays } from '../dates';

const DAYS_MAX = 31;

// 여행 만들기. 고치기와 지우기는 #24에서 더한다
export default function TripForm() {
  const me = useMember();
  const { openLogin } = useAuth();
  const navigate = useNavigate();
  const [title, setTitle] = useState('');
  const [start, setStart] = useState('');
  const [end, setEnd] = useState('');
  const [error, setError] = useState<{ field?: 'title' | 'start' | 'end'; text: string }>();
  const [saving, setSaving] = useState(false);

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
      const trip = await api<Trip>('/api/trips', 'POST', { title, startDate: start, endDate: end || null });
      // 뒤로 가도 이 화면이 다시 나와 같은 여행을 또 만들지 않게 한다
      navigate(`/trips/${trip.id}`, { replace: true });
    } catch (e) {
      setSaving(false);
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setError({ text: '쓸 수 없는 이름이나 날짜예요. 다시 확인해 주세요.' });
      else setError({ text: '만들지 못했어요. 잠시 뒤에 다시 눌러 주세요.' });
    }
  };

  const change = (set: (value: string) => void) => (e: { target: { value: string } }) => {
    set(e.target.value);
    setError(undefined);
  };

  return (
    <>
      <title>새 여행 | Re:There</title>
      <meta name="robots" content="noindex" />
      <TripCrumb here="새 여행" />
      <section className="wrap">
        <form className="form" onSubmit={save} noValidate>
          <h1 className="h1">어떤 여행인가요?</h1>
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
            <button className="btn pri" type="submit" disabled={saving}>
              여행 만들기
            </button>
          </div>
        </form>
      </section>
    </>
  );
}
