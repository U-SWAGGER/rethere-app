import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api';
import type { MyRequest } from '../api';
import { monthDay } from '../dates';
import { progress, STEPS } from '../placeRequest';

// 찾아 달라고 한 장소. 보낸 요청이 없으면 칸을 숨긴다. 중간발표까지 요청 단추를 숨기는 것과 맞춘다
export default function MyRequests() {
  const [list, setList] = useState<MyRequest[]>([]);

  // 못 읽어도 내 정보는 쓸 수 있다
  useEffect(() => {
    api<MyRequest[]>('/api/me/requests').then(setList, () => {});
  }, []);

  if (!list.length) return null;
  return (
    <section className="mew">
      <div style={{ marginBottom: '14px', display: 'flex', alignItems: 'center', gap: '12px' }}>
        <h2 className="h2" style={{ fontSize: '23px', flex: '1' }}>
          찾아 달라고 한 장소
        </h2>
        <Link to="/request" className="btn sec2">
          새로 요청하기
        </Link>
      </div>
      {list.map((r) => {
        const { step, closed } = progress(r);
        return (
          <div key={r.id} className="mer rqr">
            <span style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
              <strong style={{ display: 'block', fontWeight: '600' }}>{r.workTitle}</strong>
              <span className="sub" style={{ fontSize: '15px' }}>
                {r.episode && `${r.episode} · `}
                {r.scene}
              </span>
            </span>
            {closed ? (
              <span className="sub" style={{ fontSize: '15px' }}>
                {closed}
              </span>
            ) : (
              <span className="stp">
                {STEPS.map((text, i) => (
                  <span key={text} data-on={i === step} aria-current={i === step ? 'step' : undefined}>
                    {text}
                  </span>
                ))}
              </span>
            )}
            <span style={{ minWidth: '88px', textAlign: 'right' }}>
              {r.placeId ? (
                <Link to={`/places/${r.placeId}`} className="txt" style={{ fontSize: '15px' }} aria-label={`${r.workTitle} 장소 보기`}>
                  장소 보기
                </Link>
              ) : (
                <span className="cap">{monthDay(new Date(r.requestedAt).toLocaleDateString('sv-SE'))} 요청</span>
              )}
            </span>
          </div>
        );
      })}
    </section>
  );
}
