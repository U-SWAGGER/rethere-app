import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { api, ApiError } from '../api';
import type { Expense, TripMember } from '../api';
import { useAuth } from '../auth';

type Props = {
  tripId: number;
  me: TripMember;
  /** 이름만 적은 사람 */
  names: TripMember[];
  /** 연동했거나 확인을 부탁했다. 일행을 새로 불러온다 */
  onDone: () => void;
  onClose: () => void;
};

// 초대를 수락한 본인이, 일행이 미리 적어 둔 자기 이름을 고르는 창
export default function LinkMyselfDialog({ tripId, me, names, onDone, onClose }: Props) {
  const { openLogin } = useAuth();
  const ref = useRef<HTMLDialogElement>(null);
  const title = useRef<HTMLHeadingElement>(null);
  const busy = useRef(false);
  const [picked, setPicked] = useState<TripMember>();
  const [payers, setPayers] = useState<(number | null)[]>([]);
  const [result, setResult] = useState<'linked' | 'asked'>();
  const [error, setError] = useState('');

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
    // 안내할 때만 쓴다. 확인이 필요한지는 서버가 정하므로 불러오지 못해도 그대로 쓸 수 있다
    api<{ items: Expense[] }>(`/api/trips/${tripId}/expenses`).then(
      ({ items }) => setPayers(items.map((x) => x.payerId)),
      () => {},
    );
  }, [tripId]);
  const close = () => ref.current?.close();
  const paid = (m: TripMember) => payers.includes(m.id);

  const link = async (e: FormEvent) => {
    e.preventDefault();
    if (busy.current || !picked) return;
    busy.current = true;
    setError('');
    try {
      const answer = await api<{ asked: boolean } | undefined>(`/api/trips/${tripId}/members/${picked.id}/link`, 'POST', {
        memberId: me.id,
      });
      setResult(answer?.asked ? 'asked' : 'linked');
      title.current?.focus();
      onDone();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else if (status === 400 || status === 403 || status === 404)
        setError('그사이 일행이 바뀌었어요. 창을 닫고 다시 확인해 주세요.');
      else setError('연동하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    busy.current = false;
  };

  return (
    <dialog ref={ref} className="dlg" aria-labelledby="myself-title" onClose={onClose}>
      <div
        style={{
          marginBottom: '12px',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'flex-start',
          gap: '12px',
        }}
      >
        <h2 className="h2" id="myself-title" ref={title} tabIndex={-1} style={{ minWidth: 0, fontSize: '23px' }}>
          {!result ? '이 가운데 내 이름이 있나요?' : result === 'linked' ? '연동했어요' : '확인을 부탁했어요'}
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
      {!result && (
        <form onSubmit={link}>
          <p className="sub">들어오기 전에 일행이 이름만 적어 두었을 수 있어요. 내 이름을 고르면 내 계정과 하나로 합쳐요.</p>
          <div className="xl" role="radiogroup" aria-label="이름만 적은 사람">
            {names.map((m) => (
              <label key={m.id} className="xr lkr">
                <span className="av" data-g aria-hidden="true">
                  {[...m.name][0]}
                </span>
                <div style={{ paddingLeft: '12px' }}>
                  <strong style={{ fontWeight: '600' }}>{m.name}</strong>
                  {paid(m) && (
                    <span className="cap" style={{ display: 'block' }}>
                      낸 지출이 있어요
                    </span>
                  )}
                </div>
                <input type="radio" name="link-myself" checked={picked?.id === m.id} onChange={() => setPicked(m)} />
              </label>
            ))}
          </div>
          {picked && (
            <p className="sub" role="status" style={{ marginTop: '14px', overflowWrap: 'anywhere' }}>
              {paid(picked)
                ? `‘${picked.name}’ 이름으로 낸 지출이 있어서, 여행을 만든 사람이 확인하면 연동돼요.`
                : '연동하면 정산 인원이 한 명 줄고, 되돌릴 수 없어요.'}
            </p>
          )}
          <div style={{ marginTop: '20px', display: 'flex', gap: '8px' }}>
            <button type="button" className="btn sec2" style={{ flex: '1' }} onClick={close}>
              다음에 할게요
            </button>
            <button type="submit" className="btn pri" style={{ flex: '1' }} disabled={!picked}>
              연동하기
            </button>
          </div>
        </form>
      )}
      {result && (
        <>
          <p className="sub" style={{ overflowWrap: 'anywhere' }}>
            {result === 'linked'
              ? `이제 ‘${picked?.name}’ 대신 ${me.name} 이름으로 나와요.`
              : `여행을 만든 사람이 확인하면 ‘${picked?.name}’ 이름으로 낸 지출이 내 것으로 바뀌어요. 그때까지 정산은 그대로예요.`}
          </p>
          <button type="button" className="btn pri" style={{ width: '100%', marginTop: '20px' }} onClick={close}>
            확인
          </button>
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
