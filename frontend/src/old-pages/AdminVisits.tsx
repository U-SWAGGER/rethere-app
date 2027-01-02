import { useEffect, useState } from 'react';
import { api } from '../api';
import type { AdminVisits as Visits } from '../api';
import { SCREENS } from '@/shared/config';

// 운영: 동의한 사람이 연 화면의 수를 본다(#199). 관리자인지는 틀(Admin)에서 본다
export default function AdminVisits() {
  const [visits, setVisits] = useState<Visits>();
  const [failed, setFailed] = useState(false);

  const load = () => {
    setFailed(false);
    api<Visits>('/api/admin/visits').then(setVisits, () => setFailed(true));
  };
  useEffect(load, []);

  return (
    <>
      <title>방문 수 | Re:There</title>
      {failed && (
        <div className="empty" role="alert">
          <p className="h3">방문 수를 불러오지 못했어요</p>
          <button type="button" className="btn sec2" onClick={load}>
            다시 불러오기
          </button>
        </div>
      )}
      {!failed && visits && (
        <div style={{ maxWidth: '720px', paddingTop: '24px' }}>
          <p className="sub">
            이용 기록 분석에 동의한 사람이 화면을 연 수예요. 지금 {visits.agreed}명이 동의했어요. 로그인하지 않은 사람은 세지
            않아요.
          </p>
          <table className="vst">
            <thead>
              <tr>
                <th scope="col">화면</th>
                <th scope="col">7일</th>
                <th scope="col">30일</th>
                <th scope="col">90일</th>
              </tr>
            </thead>
            <tbody>
              {visits.screens.map((s) => (
                <tr key={s.screen}>
                  <th scope="row">{SCREENS[s.screen][0]}</th>
                  <td>{s.days7.toLocaleString()}</td>
                  <td>{s.days30.toLocaleString()}</td>
                  <td>{s.days90.toLocaleString()}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
