import type { ChangeEvent } from 'react';
import { flushSync } from 'react-dom';
import type { TripMember } from '@/shared/api';
import { amountText } from '../model/expense';
import type { ExpenseForm } from '../model/expense';
import parts from './Parts.module.css';
import styles from './TripExpenses.module.css';

/** 금액 칸. 적는 대로 쉼표를 넣는다 */
export function Amount(props: { id: string; value: string; invalid: boolean; onChange: (value: string) => void }) {
  const change = ({ target }: ChangeEvent<HTMLInputElement>) => {
    const right = target.value.length - (target.selectionStart ?? target.value.length);
    const next = amountText(target.value);
    // 쉼표를 다시 넣으면 커서가 맨 뒤로 간다. 가운데 숫자를 고칠 때 다음 숫자가 엉뚱한 곳에 들어가지 않게 바로 돌려놓는다
    flushSync(() => props.onChange(next));
    const at = Math.max(0, next.length - right);
    const spot = next[at - 1] === ',' ? at - 1 : at;
    target.setSelectionRange(spot, spot);
  };
  return (
    <div className={parts.field}>
      <label htmlFor={props.id}>금액</label>
      <span className={styles.won}>
        <input
          id={props.id}
          className={parts.input}
          inputMode="numeric"
          autoComplete="off"
          aria-invalid={props.invalid}
          value={props.value}
          onChange={change}
          placeholder="0"
        />
        <i aria-hidden="true">원</i>
      </span>
    </div>
  );
}

/** 적지 않아도 되는 칸: 낸 사람, 날짜, 메모 */
export function Extra(props: { id: string; form: ExpenseForm; members: TripMember[]; onChange: (form: ExpenseForm) => void }) {
  const { id, form, members, onChange } = props;
  return (
    <div className={styles.two}>
      <div className={parts.field}>
        <label htmlFor={`${id}-payer`}>
          낸 사람 <small>선택</small>
        </label>
        <select
          id={`${id}-payer`}
          className={parts.input}
          value={form.payer}
          onChange={(e) => onChange({ ...form, payer: e.target.value })}
        >
          <option value="">안 적음</option>
          {members
            .filter((m) => m.inSettlement)
            .map((m) => (
              <option key={m.id} value={m.id}>
                {m.name}
                {m.status === 'LEFT' && m.name !== '탈퇴한 일행' && ' (나감)'}
              </option>
            ))}
        </select>
      </div>
      <div className={parts.field}>
        <label htmlFor={`${id}-date`}>
          날짜 <small>선택</small>
        </label>
        <input
          id={`${id}-date`}
          type="date"
          className={parts.input}
          min="1900-01-01"
          max="2100-12-31"
          value={form.date}
          onChange={(e) => onChange({ ...form, date: e.target.value })}
        />
      </div>
      <div className={`${parts.field} ${styles.memo}`}>
        <label htmlFor={`${id}-memo`}>
          메모 <small>선택</small>
        </label>
        <input
          id={`${id}-memo`}
          className={parts.input}
          maxLength={60}
          autoComplete="off"
          value={form.memo}
          onChange={(e) => onChange({ ...form, memo: e.target.value })}
          placeholder="예: 조식 포함"
        />
      </div>
    </div>
  );
}
