import { useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { won } from '@/entities/settlement';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Expense, TripMember } from '@/shared/api';
import { withTag } from '@/shared/lib';
import { Button, Dialog } from '@/shared/ui';
import styles from './LinkDialog.module.css';
import parts from './Parts.module.css';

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
  // 창 안의 내용이 바뀌면 누른 단추가 사라진다. 키보드의 위치를 여기로 옮긴다
  const body = useRef<HTMLDivElement>(null);
  const busy = useRef(false);
  const [picked, setPicked] = useState(asked);
  const [change, setChange] = useState<{ to: TripMember; paid: number[]; total: number; count: number }>();
  const [error, setError] = useState('');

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
        body.current?.focus();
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
    body.current?.focus();
  };

  return (
    <Dialog
      ref={ref}
      title={change ? `${target.name}, ${withTag(change.to.name, change.to.tag)} 님이 같은 사람인가요?` : `‘${target.name}’ 님은 누구인가요?`}
      onClose={onClose}
    >
      <div ref={body} tabIndex={-1} className={`${parts.body} ${parts.stack}`}>
        {!change && (
          <form className={parts.stack} onSubmit={next}>
            <p className={parts.sub}>이름만 적어 둔 사람이 초대를 수락했다면, 일행 가운데 누구인지 골라 주세요.</p>
            <div className={parts.rows} role="radiogroup" aria-label="일행">
              {joined.map((m) => (
                <label key={m.id}>
                  <span className={parts.face} aria-hidden="true">
                    {[...m.name][0]}
                  </span>
                  <span className={parts.grow}>
                    <strong>{withTag(m.name, m.tag)}</strong>
                  </span>
                  <input type="radio" name="link-to" checked={picked === m.id} onChange={() => setPicked(m.id)} />
                </label>
              ))}
            </div>
            <Button look="ink" type="submit" disabled={!picked}>
              다음
            </Button>
          </form>
        )}
        {change && (
          <>
            <p className={parts.sub}>이으면 적어 둔 지출과 정산이 {change.to.name} 님에게 옮겨 가요. 이은 뒤에는 되돌릴 수 없어요.</p>
            <dl className={styles.change}>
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
                  <small>
                    총액 {won(change.total)}은 그대로이고, 한 사람당 {won(Math.floor(change.total / change.count))}에서{' '}
                    {won(Math.floor(change.total / (change.count - 1)))}이 돼요
                  </small>
                )}
              </dd>
            </dl>
            <div className={parts.pair}>
              <Button onClick={back}>다시 고르기</Button>
              <Button
                look="ink"
                onClick={() => {
                  close();
                  onLink(change.to);
                }}
              >
                같은 사람이에요
              </Button>
            </div>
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

const sum = (amounts: number[]) => amounts.reduce((a, b) => a + b, 0);
