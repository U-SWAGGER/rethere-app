import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Expense, TripMember } from '@/shared/api';
import { Button, Dialog } from '@/shared/ui';
import parts from './Parts.module.css';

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
  // 창 안의 내용이 바뀌면 누른 단추가 사라진다. 키보드의 위치를 여기로 옮긴다
  const body = useRef<HTMLDivElement>(null);
  const busy = useRef(false);
  const [picked, setPicked] = useState<TripMember>();
  const [payers, setPayers] = useState<(number | null)[]>([]);
  const [result, setResult] = useState<'linked' | 'asked'>();
  const [error, setError] = useState('');

  useEffect(() => {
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
      body.current?.focus();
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
    <Dialog
      ref={ref}
      title={!result ? '이 가운데 내 이름이 있나요?' : result === 'linked' ? '연동했어요' : '확인을 부탁했어요'}
      onClose={onClose}
    >
      <div ref={body} tabIndex={-1} className={`${parts.body} ${parts.stack}`}>
        {!result && (
          <form className={parts.stack} onSubmit={link}>
            <p className={parts.sub}>들어오기 전에 일행이 이름만 적어 두었을 수 있어요. 내 이름을 고르면 내 계정과 하나로 합쳐요.</p>
            <div className={parts.rows} role="radiogroup" aria-label="이름만 적은 사람">
              {names.map((m) => (
                <label key={m.id}>
                  <span className={parts.face} data-off="true" aria-hidden="true">
                    {[...m.name][0]}
                  </span>
                  <span className={parts.grow}>
                    <strong>{m.name}</strong>
                    {paid(m) && <small>낸 지출이 있어요</small>}
                  </span>
                  <input type="radio" name="link-myself" checked={picked?.id === m.id} onChange={() => setPicked(m)} />
                </label>
              ))}
            </div>
            {picked && (
              <p className={parts.sub} role="status">
                {paid(picked)
                  ? `‘${picked.name}’ 이름으로 낸 지출이 있어서, 여행을 만든 사람이 확인하면 연동돼요.`
                  : '연동하면 정산 인원이 한 명 줄고, 되돌릴 수 없어요.'}
              </p>
            )}
            <div className={parts.pair}>
              <Button onClick={close}>다음에 할게요</Button>
              <Button look="ink" type="submit" disabled={!picked}>
                연동하기
              </Button>
            </div>
          </form>
        )}
        {result && (
          <>
            <p className={parts.sub}>
              {result === 'linked'
                ? `이제 ‘${picked?.name}’ 대신 ${me.name} 이름으로 나와요.`
                : `여행을 만든 사람이 확인하면 ‘${picked?.name}’ 이름으로 낸 지출이 내 것으로 바뀌어요. 그때까지 정산은 그대로예요.`}
            </p>
            <Button look="ink" onClick={close}>
              확인
            </Button>
          </>
        )}
        {error && (
          <p role="alert" className={parts.error}>
            {error}
          </p>
        )}
      </div>
    </Dialog>
  );
}
