import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { Trip } from '../api';
import { useAuth } from '../auth';
import { period } from '../dates';

// 내 기록의 여행 일정. 사진은 보여줄 장소 사진이 생기면 더한다
export default function Trips() {
  const [trips, setTrips] = useState<Trip[]>();
  const [deleted, setDeleted] = useState<Trip[]>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const { openLogin } = useAuth();

  const load = useCallback(async () => {
    const [mine, gone] = await Promise.all([api<Trip[]>('/api/trips'), api<Trip[]>('/api/trips/deleted')]);
    setTrips(mine);
    setDeleted(gone);
  }, []);

  useEffect(() => {
    load().catch(() => setError('불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'));
  }, [load]);

  const restore = async (id: number) => {
    setBusy(true);
    setError('');
    try {
      await api(`/api/trips/${id}/restore`, 'POST');
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 404) setError('되살릴 수 없는 여행이에요. 30일이 지났거나 이미 되살렸어요.');
      else setError('되살리지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    await load().catch(() => {});
    setBusy(false);
  };

  return (
    <div style={{ paddingTop: '32px' }}>
      <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: '20px' }}>
        <Link to="/trips/new" className="btn pri">
          <svg
            width="18"
            height="18"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            aria-hidden="true"
          >
            <path d="M12 5v14M5 12h14" />
          </svg>
          새 여행 만들기
        </Link>
      </div>
      {error && (
        <p role="alert" className="bad" style={{ marginBottom: '20px' }}>
          {error}
        </p>
      )}
      {trips?.length === 0 && (
        <div className="empty">
          <p className="h3">아직 만든 여행이 없어요</p>
          <p className="sub">이름과 가는 날만 정하면 바로 시작할 수 있어요.</p>
        </div>
      )}
      {trips?.map((t) => (
        <article
          key={t.id}
          style={{
            padding: '24px 0',
            borderTop: '1px solid #d9d2c6',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: '16px 32px',
          }}
        >
          <div style={{ minWidth: '0' }}>
            <h2 className="h2" style={{ fontSize: '23px' }}>
              {t.title}
            </h2>
            <p className="sub">{period(t.startDate, t.endDate)}, {t.placeCount}곳</p>
          </div>
          <Link to={`/trips/${t.id}`} className="btn sec2" aria-label={`${t.title} 여행 열기`}>
            여행 열기
          </Link>
        </article>
      ))}
      {deleted?.map((t) => (
        <div key={t.id} className="und" style={{ marginTop: '16px', padding: '12px 20px' }}>
          <span>
            <strong style={{ fontWeight: '600' }}>{t.title}</strong>
            <span className="cap" style={{ display: 'block' }}>
              지운 여행이에요. 30일 안에 되살릴 수 있어요.
            </span>
          </span>
          <button
            type="button"
            className="txt"
            style={{ flex: 'none', fontSize: '15px' }}
            aria-label={`${t.title} 되살리기`}
            disabled={busy}
            onClick={() => restore(t.id)}
          >
            되살리기
          </button>
        </div>
      ))}
    </div>
  );
}
