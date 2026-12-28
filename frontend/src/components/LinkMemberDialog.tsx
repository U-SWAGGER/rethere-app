import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { api, ApiError } from '../api';
import type { Expense, TripMember } from '../api';
import { useAuth } from '../auth';
import { won } from '../settlement';

type Props = {
  tripId: number;
  /** 이름만 적은 사람 */
  target: TripMember;
  /** 이을 수 있는 일행 */
  joined: TripMember[];
  /** 본인이라고 한 사람. 미리 골라 둔다 */
  asked?: number;
  /** 일행을 새로 불러온다 */
  load: () => Promise<TripMember[]>;
  onLink: (to: TripMember) => void;
  onClose: () => void;
};

// 만든 사람이 이름만 적은 사람과 가입한 일행을 잇는 창. 고른 다음 무엇이 바뀌는지 보여주고 한 번 더 묻는다
export default function LinkMemberDialog({ tripId, target, joined, asked, load, onLink, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const title = useRef<HTMLHeadingElement>(null);
  const busy = useRef(false);
  const [picked, setPicked] = useState(asked);
  const [change, setChange] = useState<{ to: TripMember; paid: number[]; total: number; count: number }>();
  const [error, setError] = useState('');

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);
  const close = () => ref.current?.close();

  const next = async (e: FormEvent) => {
    e.preventDefault();
    if (busy.current) return;
    busy.current = true;
    setError('');
    try {
      const [{ items }, list] = await Promise.all([api<{ items: Expense[] }>(`/api/trips/${tripId}/expenses`), load()]);
      const to = list.find((m) => m.id === picked && m.status === 'JOINED');
      if (to && list.some((m) => m.id === target.id)) {
        setChange({
          to,
          paid: items.filter((x) => x.payerId === target.id).map((x) => x.amount),
          total: sum(items.map((x) => x.amount)),
          count: list.filter((m) => m.inSettlement).length,
        });
        title.current?.focus();
      } else setError('그사이 일행이 바뀌었어요. 창을 닫고 다시 확인해 주세요.');
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else setError('불러오지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    busy.current = false;
  };

  const back = () => {
    setChange(undefined);
    title.current?.focus();
  };

  return (
    <dialog ref={ref} className="dlg" aria-labelledby="link-title" onClose={onClose}>
      <div
        style={{
          marginBottom: '12px',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'flex-start',
          gap: '12px',
        }}
      >
        <h2
          className="h2"
          id="link-title"
          ref={title}
          tabIndex={-1}
          style={{ minWidth: 0, fontSize: '23px', overflowWrap: 'anywhere' }}
        >
          {change ? `${target.name}, ${change.to.name} 님이 같은 사람인가요?` : `‘${target.name}’ 님은 누구인가요?`}
        </h2>
        <button type="button" className="ib" style={{ flex: 'none', margin: '-6px -8px 0 0' }} aria-label="닫기" onClick={close}>
          <svg
            width="22"
            height="22"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="M6 6l12 12M18 6 6 18" />
          </svg>
        </button>
      </div>
      {!change && (
        <form onSubmit={next}>
          <p className="sub">이름만 적어 둔 사람이 초대를 수락했다면, 일행 가운데 누구인지 골라 주세요.</p>
          <div className="xl" role="radiogroup" aria-label="일행">
            {joined.map((m) => (
              <label key={m.id} className="xr lkr">
                <span className="av" aria-hidden="true">
                  {[...m.name][0]}
                </span>
                <div style={{ paddingLeft: '12px' }}>
                  <strong style={{ fontWeight: '600' }}>{m.name}</strong>
                </div>
                <input type="radio" name="link-to" checked={picked === m.id} onChange={() => setPicked(m.id)} />
              </label>
            ))}
          </div>
          <button type="submit" className="btn pri" style={{ width: '100%', marginTop: '20px' }} disabled={!picked}>
            다음
          </button>
        </form>
      )}
      {change && (
        <>
          <p className="sub">이으면 적어 둔 지출과 정산이 {change.to.name} 님에게 옮겨 가요. 이은 뒤에는 되돌릴 수 없어요.</p>
          <dl className="lkd">
            <dt>지출</dt>
            <dd>
              {change.paid.length
                ? `${change.paid.length}건, ${won(sum(change.paid))}이 ${change.to.name} 님이 낸 것으로 바뀌어요`
                : `${target.name} 이름으로 낸 지출은 없어요`}
            </dd>
            <dt>인원</dt>
            <dd>
              {change.count}명에서 {change.count - 1}명으로 줄어요
              {change.total > 0 && (
                <span className="cap">
                  총액 {won(change.total)}은 그대로이고, 한 사람당 {won(Math.floor(change.total / change.count))}에서{' '}
                  {won(Math.floor(change.total / (change.count - 1)))}이 돼요
                </span>
              )}
            </dd>
            {change.total > 0 && (
              <>
                <dt>송금</dt>
                <dd>이미 누른 송금 확인은 풀려서 다시 눌러야 해요</dd>
              </>
            )}
          </dl>
          <div style={{ marginTop: '20px', display: 'flex', gap: '8px' }}>
            <button type="button" className="btn sec2" style={{ flex: '1' }} onClick={back}>
              다시 고르기
            </button>
            <button
              type="button"
              className="btn pri"
              style={{ flex: '1' }}
              onClick={() => {
                close();
                onLink(change.to);
              }}
            >
              같은 사람이에요
            </button>
          </div>
        </>
      )}
      {error && (
        <p role="alert" className="bad" style={{ marginTop: '10px' }}>
          {error}
        </p>
      )}
    </dialog>
  );
}

const sum = (amounts: number[]) => amounts.reduce((a, b) => a + b, 0);
