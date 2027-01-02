import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import type { TripDetail, TripPlace } from '@/shared/api';
import { countDays, dayOf, monthDay } from '@/shared/lib';
import { Button, Chips } from '@/shared/ui';
import { KIND } from '../model/draft';
import type { Draft, Fields, Kind } from '../model/draft';
import styles from './ItemForm.module.css';
import parts from './Parts.module.css';

const NAME_MAX = 30;
const MEMO_MAX = 60;

type Props = {
  item?: TripPlace;
  trip: TripDetail;
  draft: Draft;
  onChange: (draft: Draft) => void;
  onSave: (fields: Fields) => void;
  onClose: () => void;
  onDrop?: () => void;
};

// 담은 것을 적거나 고치는 칸. item이 없으면 촬영지가 아닌 것을 새로 적는다. 촬영지의 이름과 종류는 고치지 않는다
export default function ItemForm({ item, trip, draft, onChange, onSave, onClose, onDrop }: Props) {
  const isPlace = item?.kind === 'PLACE';
  const { name, kind, day, time, memo, first } = draft;
  const set = (part: Partial<Draft>) => onChange({ ...draft, ...part });
  const [error, setError] = useState('');
  // id를 pan으로 짓지 않는다. 카드 번호를 뜻하는 말이라 iPhone이 카드 칸으로 볼 수 있다
  const id = useId();

  const save = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!isPlace && !name.trim()) return setError('할 일이나 장소를 적어 주세요.');
    if (!isPlace && !kind) return setError('숙소, 식사, 기타 가운데 하나를 골라 주세요.');
    // 덜 적은 시간은 빈 값으로 읽힌다. 그대로 두면 적어 둔 시간이 말없이 지워진다
    if (e.currentTarget.querySelector<HTMLInputElement>('[type=time]')!.validity.badInput)
      return setError('시간을 끝까지 적거나 모두 지워 주세요.');
    setError('');
    const fields: Fields = { ...(!isPlace && { name, kind }), ...(item && { day }), time: time || null, memo: memo || null };
    onSave(
      first
        ? Object.fromEntries(Object.entries(fields).filter(([key, value]) => value !== first[key as keyof Fields]))
        : fields,
    );
  };

  return (
    <form className={styles.form} onSubmit={save} noValidate>
      {!isPlace && (
        <div className={parts.field}>
          <label htmlFor={`${id}-title`}>할 일이나 장소</label>
          <input
            id={`${id}-title`}
            className={parts.input}
            maxLength={NAME_MAX}
            autoComplete="off"
            autoFocus
            value={name}
            onChange={(e) => set({ name: e.target.value })}
            placeholder="예: 점심"
          />
        </div>
      )}
      <div className={item ? styles.two : undefined}>
        {item && (
          <div className={parts.field}>
            <label htmlFor={`${id}-day`}>날짜</label>
            <select
              id={`${id}-day`}
              className={parts.input}
              autoFocus={isPlace}
              value={day ?? ''}
              onChange={(e) => set({ day: e.target.value ? Number(e.target.value) : null })}
            >
              {Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) => i + 1).map((d) => (
                <option key={d} value={d}>
                  {d}일, {monthDay(dayOf(trip.startDate, d))}
                </option>
              ))}
              <option value="">안 정함</option>
            </select>
          </div>
        )}
        <div className={parts.field}>
          <label htmlFor={`${id}-time`}>
            시간 <small>선택</small>
          </label>
          <input id={`${id}-time`} type="time" className={parts.input} value={time} onChange={(e) => set({ time: e.target.value })} />
        </div>
      </div>
      {!isPlace && (
        <div className={parts.field}>
          <span className={parts.label}>종류</span>
          {/* 아직 고르지 않았으면 아무것도 눌려 있지 않다 */}
          <Chips<Kind | 'none'>
            label="종류"
            options={(Object.keys(KIND) as Kind[]).map((k) => ({ value: k, label: KIND[k] }))}
            value={kind ?? 'none'}
            onChange={(k) => k !== 'none' && set({ kind: k })}
          />
        </div>
      )}
      <div className={parts.field}>
        <label htmlFor={`${id}-memo`}>
          메모 <small>선택{isPlace && '. 보기 링크를 받은 사람에게도 보여요'}</small>
        </label>
        <input
          id={`${id}-memo`}
          className={parts.input}
          maxLength={MEMO_MAX}
          autoComplete="off"
          value={memo}
          onChange={(e) => set({ memo: e.target.value })}
          placeholder="예: 표 먼저 끊기"
        />
      </div>
      {error && (
        <p role="alert" className={parts.error}>
          {error}
        </p>
      )}
      <div className={styles.done}>
        <Button look="ink" type="submit">
          {item ? '저장' : '추가'}
        </Button>
        <button className={parts.text} type="button" onClick={onClose}>
          닫기
        </button>
        {onDrop && (
          <button className={parts.text} type="button" onClick={onDrop}>
            일정에서 빼기
          </button>
        )}
      </div>
    </form>
  );
}
