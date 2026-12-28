import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { Trip } from '../api';
import { useMember } from '../auth';
import { canShareKakao, openKakao } from '../kakaoShare';
import { settlementToKakao } from '../message';
import { cards, notice, withNames } from '../settlement';
import type { Settlement as SettlementData } from '../settlement';
import NotFound from './NotFound';

const SMALL = { minHeight: '44px', padding: '0 16px', fontSize: '15px' };

// 정산 상세: 누가 누구에게 얼마를 보내는지
export default function Settlement() {
  const { tripId } = useParams();
  const memberId = useMember()?.id;
  const [trip, setTrip] = useState<Trip>();
  const [data, setData] = useState<SettlementData>();
  const [error, setError] = useState<number>();
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();
  const [shareProblem, setShareProblem] = useState<string>();
  const base = `/api/trips/${tripId}`;

  useEffect(() => {
    if (memberId === undefined) return;
    let open = true;
    setTrip(undefined);
    setData(undefined);
    setError(undefined);
    setMessage(undefined);
    setShareProblem(undefined);
    Promise.all([api<Trip>(base), api<SettlementData>(`${base}/settlement`)]).then(
      ([t, s]) => {
        if (!open) return;
        setTrip(t);
        setData(s);
      },
      (e) => open && setError(e instanceof ApiError ? e.status : 0),
    );
    return () => {
      open = false;
    };
  }, [memberId, base]);

  // 없는 여행과 볼 수 없는 여행을 서버가 똑같이 404로 준다. 숫자가 아닌 주소는 400이다
  if (error === 404 || error === 400) return <NotFound />;
  if (error !== undefined)
    return (
      <p role="alert" className="wrap bad" style={{ paddingTop: '48px' }}>
        {error === 409
          ? '정산을 계산할 수 없어요. 여행 정산에서 지출의 낸 사람을 확인해 주세요.'
          : '불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'}
      </p>
    );
  if (!trip || !data) return null;

  const copy = (amount: number) =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(String(amount)))
      .then(
        () => setMessage({ text: '금액을 복사했어요.' }),
        () => setMessage({ text: '복사하지 못했어요. 금액을 직접 적어 주세요.', error: true }),
      );

  const sendKakao = async () => {
    setShareProblem(undefined);
    const problem = await openKakao(
      settlementToKakao({ ...trip, settlement: withNames(data) }),
      '여행의 메시지 작성에서 복사해 보내 주세요.',
    );
    setShareProblem(problem);
  };

  const news = notice(data);
  const sums = [
    { name: '총 지출', value: data.total, unit: '원' },
    { name: '한 사람당', value: data.perPerson, unit: '원' },
    { name: '함께한 사람', value: data.memberCount, unit: '명' },
  ];

  return (
    <>
      <title>{`${trip.title} 정산 | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <nav className="crumb wrap" style={{ maxWidth: '816px' }} aria-label="지금 위치">
        <Link to={`/trips/${trip.id}`}>{trip.title}</Link>
        <svg
          width="16"
          height="16"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <path d="M9.500 5.500 16 12l-6.500 6.500" />
        </svg>
        <span>정산</span>
      </nav>
      <section className="wrap" style={{ maxWidth: '816px' }}>
        <h1 className="h1">{trip.title} 정산</h1>
        <div className="stsum">
          {sums.map((s) => (
            <div key={s.name}>
              <p className="cap">{s.name}</p>
              <p className="tot" style={{ margin: '0' }}>
                <b>{s.value.toLocaleString('ko-KR')}</b>
                <span>{s.unit}</span>
              </p>
            </div>
          ))}
        </div>
        <div role="status">
          {news && (
            <p className="und" style={{ margin: '0 0 16px', padding: '14px 20px' }}>
              {news}
            </p>
          )}
          {message && !message.error && (
            <p className="sub" style={{ marginBottom: '16px' }}>
              {message.text}
            </p>
          )}
        </div>
        {message?.error && (
          <p role="alert" className="bad" style={{ marginBottom: '16px' }}>
            {message.text}
          </p>
        )}
        <div style={{ display: 'grid', gap: '16px' }}>
          {data.transfers.length > 0 &&
            cards(data).map((m) => (
              <section key={m.id} className="tpb" aria-labelledby={`member-${m.id}`}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
                  <span className="av" data-g={m.status === 'NAME_ONLY'} aria-hidden="true">
                    {[...m.name][0]}
                  </span>
                  <h2 className="h3" id={`member-${m.id}`} style={{ flex: '1', minWidth: '0' }}>
                    {m.name}
                    {m.me && <span className="cap"> 나</span>}
                  </h2>
                  <strong style={{ fontWeight: '700' }}>{m.sum}</strong>
                </div>
                {!m.lines.length && (
                  <p className="sub" style={{ marginTop: '8px' }}>
                    정산할 금액이 없습니다
                  </p>
                )}
                {m.lines.map(({ transfer: t, title, copyable }) => (
                  <div key={`${t.fromId}-${t.toId}`} className="stw">
                    <span style={{ flex: '1', minWidth: '180px' }}>{title}</span>
                    <b>{t.amount.toLocaleString('ko-KR')}원</b>
                    {copyable && (
                      <button
                        type="button"
                        className="btn sec2"
                        style={SMALL}
                        aria-label={`${title} 복사`}
                        onClick={() => copy(t.amount)}
                      >
                        금액 복사
                      </button>
                    )}
                  </div>
                ))}
              </section>
            ))}
        </div>
        {canShareKakao && data.total > 0 && (
          <>
            <button type="button" className="btn pri" style={{ width: '100%', marginTop: '24px' }} onClick={sendKakao}>
              카카오톡으로 정산 내역 공유
            </button>
            {shareProblem && (
              <p role="alert" className="bad" style={{ marginTop: '10px' }}>
                {shareProblem}
              </p>
            )}
            <p className="cap" style={{ marginTop: '10px' }}>
              보내기 전에 일행이 아닌 사람이 있는 방인지 확인하세요.
            </p>
          </>
        )}
        <p className="cap" style={{ marginTop: '16px' }}>
          일행만 이 화면을 볼 수 있어요. 실제로 돈이 오갔는지는 확인하지 않아요.
        </p>
      </section>
    </>
  );
}
