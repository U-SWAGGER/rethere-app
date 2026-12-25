import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api';
import type { Trip } from '../api';
import { period } from '../dates';

// 내 기록의 여행 일정. 담은 곳의 수와 사진은 장소 담기(#25), 지운 여행은 되살리기(#24)에서 더한다
export default function Trips() {
  const [trips, setTrips] = useState<Trip[]>();
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    api<Trip[]>('/api/trips').then(setTrips, () => setFailed(true));
  }, []);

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
      {failed && (
        <p role="alert" className="bad">
          불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.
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
            <p className="sub">{period(t.startDate, t.endDate)}</p>
          </div>
          <Link to={`/trips/${t.id}`} className="btn sec2" aria-label={`${t.title} 여행 열기`}>
            여행 열기
          </Link>
        </article>
      ))}
    </div>
  );
}
