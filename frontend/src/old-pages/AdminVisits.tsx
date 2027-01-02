import { useEffect, useState } from 'react';
import { api } from '../api';
import type { AdminVisits as Visits } from '../api';
import { CHANNELS, SCREENS } from '@/shared/config';

const channelName = (channel: Visits['channels'][number]['channel'] | 'UNKNOWN') =>
  channel === 'NONE' ? '꼬리표 없음' : channel === 'UNKNOWN' ? '모름' : CHANNELS[channel][0];

type Row = { name: string; days7: number; days30: number; days90: number };

function Counts({ title, head, rows }: { title: string; head: string; rows: Row[] }) {
  return (
    <table className="vst" aria-label={title}>
      <thead>
        <tr>
          <th scope="col">{head}</th>
          <th scope="col">7일</th>
          <th scope="col">30일</th>
          <th scope="col">90일</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((r) => (
          <tr key={r.name}>
            <th scope="row">{r.name}</th>
            <td>{r.days7.toLocaleString()}</td>
            <td>{r.days30.toLocaleString()}</td>
            <td>{r.days90.toLocaleString()}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

// 운영: 화면을 연 횟수(#199, #266)와 채널별 가입 수를 본다. 관리자인지는 틀(Admin)에서 본다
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
          <p>
            <strong>사람 수가 아니라 연 횟수이고, 정확하지 않을 수 있어요.</strong> 새로고침과 로봇이 섞이고, 누가 일부러 늘릴
            수도 있어요.
          </p>

          <h2 className="h3" style={{ marginTop: '36px' }}>로그인하지 않은 사람</h2>
          <p className="sub">누구인지 알 수 있는 값은 남기지 않아요. 채널은 꼬리표가 붙은 링크로 들어온 첫 화면만 세요.</p>
          <Counts
            title="채널마다 들어온 횟수"
            head="채널"
            rows={visits.channels.filter((c) => c.channel !== 'NONE').map((c) => ({ ...c, name: channelName(c.channel) }))}
          />
          <Counts
            title="로그인하지 않은 사람이 화면을 연 횟수"
            head="화면"
            rows={visits.guests.map((s) => ({ ...s, name: SCREENS[s.screen][0] }))}
          />

          <h2 className="h3" style={{ marginTop: '36px' }}>채널별 가입</h2>
          <p className="sub">
            끝난 주만 보여요. 이용 기록 분석에 동의하지 않았거나 꼬리표 없이 온 사람은 “모름”이에요.
            그래서 채널별 가입은 실제보다 적게 보여요.
          </p>
          {visits.signups.length === 0 ? (
            <p style={{ marginTop: '18px' }}>아직 끝난 주의 가입이 없어요.</p>
          ) : (
            <table className="vst" aria-label="채널별 가입 수">
              <thead>
                <tr>
                  <th scope="col">주 (월요일)</th>
                  <th scope="col">채널</th>
                  <th scope="col">가입</th>
                </tr>
              </thead>
              <tbody>
                {visits.signups.map((s) => (
                  <tr key={s.week + s.channel}>
                    <th scope="row">{s.week}</th>
                    <td>{channelName(s.channel)}</td>
                    <td>{s.signups.toLocaleString()}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}

          <h2 className="h3" style={{ marginTop: '36px' }}>동의한 회원</h2>
          <p className="sub">이용 기록 분석에 동의한 회원이 화면을 연 횟수예요. 지금 {visits.agreed}명이 동의했어요.</p>
          <Counts
            title="동의한 회원이 화면을 연 횟수"
            head="화면"
            rows={visits.screens.map((s) => ({ ...s, name: SCREENS[s.screen][0] }))}
          />
        </div>
      )}
    </>
  );
}
