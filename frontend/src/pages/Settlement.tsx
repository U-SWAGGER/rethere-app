import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api, ApiError } from '../api';
import type { Trip } from '../api';
import { useAuth, useMember } from '../auth';
import { cards, myPrevious, notice } from '../settlement';
import type { CheckType, Settlement as SettlementData } from '../settlement';
import NotFound from './NotFound';

const SMALL = { minHeight: '44px', padding: '0 16px', fontSize: '15px' };

// 정산 상세: 누가 누구에게 얼마를 보내는지와, 보냈는지 받았는지. 카카오톡 공유는 #47에서 더한다
export default function Settlement() {
  const { tripId } = useParams();
  const memberId = useMember()?.id;
  const { openLogin } = useAuth();
  const [trip, setTrip] = useState<Trip>();
  const [data, setData] = useState<SettlementData>();
  const [error, setError] = useState<number>();
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();
  const base = `/api/trips/${tripId}`;

  const load = useCallback(() => api<SettlementData>(`${base}/settlement`), [base]);

  useEffect(() => {
    if (memberId === undefined) return;
    let open = true;
    setTrip(undefined);
    setData(undefined);
    setError(undefined);
    setMessage(undefined);
    Promise.all([api<Trip>(base), load()]).then(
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
  }, [memberId, base, load]);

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

  // 저장하는 동안 단추를 disabled로 두면 키보드의 위치를 잃는다. 대신 눌러도 보내지 않는다
  const save = async (request: () => Promise<SettlementData>, done: string) => {
    if (busy) return;
    setBusy(true);
    setMessage(undefined);
    try {
      setData(await request());
      setMessage({ text: done });
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 404) setError(404);
      else if (status === 409) {
        // 새 금액을 보여주기만 한다. 본 적 없는 금액을 저절로 누르지 않는다
        try {
          setData(await load());
          setMessage({ text: '그사이 정산이 바뀌었어요. 새 금액을 확인하고 다시 눌러 주세요.', error: true });
        } catch (again) {
          setError(again instanceof ApiError ? again.status : 0);
        }
      } else setMessage({ text: '저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
    } finally {
      setBusy(false);
    }
  };

  type Pair = { fromId: number; toId: number; amount: number };
  const { revision } = data;
  const press = ({ fromId, toId, amount }: Pair, type: CheckType) =>
    save(
      () => api(`${base}/settlement/checks`, 'PUT', { fromId, toId, type, amount, revision }),
      type === 'SENT' ? '보냈다고 표시했어요.' : '받았다고 표시했어요.',
    );
  const undo = ({ fromId, toId }: Pair, type: CheckType, done = '되돌렸어요.') =>
    save(
      () => api(`${base}/settlement/checks?fromId=${fromId}&toId=${toId}&type=${type}&revision=${revision}`, 'DELETE'),
      done,
    );

  const copy = (amount: number) =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(String(amount)))
      .then(
        () => setMessage({ text: '금액을 복사했어요.' }),
        () => setMessage({ text: '복사하지 못했어요. 금액을 직접 적어 주세요.', error: true }),
      );

  const news = notice(data);
  const previous = myPrevious(data);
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
              {data.state === 'DONE' ? <strong>{news}</strong> : news}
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
          {previous.length > 0 && (
            <section className="tpb" aria-labelledby="previous-title">
              <h2 className="h3" id="previous-title">
                정산이 바뀌기 전에 누른 확인
              </h2>
              <p className="sub" style={{ marginTop: '6px' }}>
                앱은 실제 송금을 확인하거나 새 금액에서 빼지 않아요. 남은 금액은 서로 확인하세요.
              </p>
              {previous.map(({ check, own, text }) => (
                <div key={`${check.fromId}-${check.toId}-${check.type}`} className="stw">
                  <span style={{ flex: '1', minWidth: '180px' }}>{text}</span>
                  {own && (
                    <button
                      type="button"
                      className="btn sec2"
                      style={SMALL}
                      aria-disabled={busy}
                      aria-label={`${text}. 이 표시 지우기`}
                      onClick={() => undo(check, check.type, '예전 표시를 지웠어요.')}
                    >
                      지우기
                    </button>
                  )}
                </div>
              ))}
            </section>
          )}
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
                {m.lines.map(({ transfer: t, title, note, action }) => (
                  <div key={`${t.fromId}-${t.toId}`} className="stw">
                    <span style={{ flex: '1', minWidth: '180px' }}>
                      <span style={{ display: 'block' }}>{title}</span>
                      <span className="cap">{note}</span>
                    </span>
                    <b>{t.amount.toLocaleString('ko-KR')}원</b>
                    {action && (
                      <span style={{ display: 'flex', gap: '8px' }}>
                        {action.type === 'SENT' && (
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
                        <button
                          type="button"
                          className="btn sec2"
                          style={SMALL}
                          aria-disabled={busy}
                          aria-label={`${title}, ${action.label}${action.on ? ' 되돌리기' : ''}`}
                          onClick={() => (action.on ? undo(t, action.type) : press(t, action.type))}
                        >
                          {action.on ? '되돌리기' : action.label}
                        </button>
                      </span>
                    )}
                  </div>
                ))}
              </section>
            ))}
        </div>
        <p className="cap" style={{ marginTop: '16px' }}>
          일행만 이 화면을 볼 수 있어요. 누른 것만 표시하고, 실제로 돈이 오갔는지는 확인하지 않아요.
        </p>
      </section>
    </>
  );
}
