import { useId, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router';
import { VisitWarning } from '@/entities/place';
import { useAsMember } from '@/entities/user';
import type { PlaceDetail } from '@/shared/api';
import { countDays, dayOf, monthDay, period } from '@/shared/lib';
import { Button, Dialog, Icon } from '@/shared/ui';
import { canPickDay } from '../model/newTrip';
import { useAddToTrip } from '../model/useAddToTrip';
import styles from './AddToTrip.module.css';

// "여행에 담기" 단추와 창. 담을 수 없는 곳에는 부르는 쪽이 붙이지 않는다. 서버도 다시 확인한다
export function AddToTrip({ place, className }: { place: PlaceDetail; className?: string }) {
  const asMember = useAsMember();
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button look="ink" className={`${styles.open} ${className ?? ''}`} onClick={() => asMember(() => setOpen(true), '여행에 담으려면')}>
        <Icon name="calendar-plus" size={19} />
        여행에 담기
      </Button>
      {open && <AddDialog place={place} onClose={() => setOpen(false)} />}
    </>
  );
}

function AddDialog({ place, onClose }: { place: PlaceDetail; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  // 여행마다 고른 날. 비어 있으면 날짜를 나중에 정한다
  const [days, setDays] = useState<Record<number, string>>({});
  const { trips, memo, setMemo, form, length, change, added, error, busy, asking, stopAsking, add, create } = useAddToTrip(
    place.id,
    () => ref.current?.close(),
  );
  const submit = (e: FormEvent) => {
    e.preventDefault();
    create();
  };

  return (
    <>
      <Dialog ref={ref} title="일정에 담기" sub={place.name} onClose={onClose}>
        <label className={styles.field} htmlFor={`${id}-memo`}>
          <span>
            메모 <small>선택. 보기 링크를 받은 사람에게도 보여요</small>
          </span>
          <input
            id={`${id}-memo`}
            maxLength={60}
            autoComplete="off"
            value={memo}
            onChange={(e) => setMemo(e.target.value)}
            placeholder="예: 표 먼저 끊기"
          />
        </label>
        <div role="status" className={styles.done}>
          {added && (
            <p>
              {added.trip.title} {added.day ? `${added.day}일에` : '일정에'} 담았어요.{' '}
              <Link to={`/trips/${added.trip.id}`}>여행 보기</Link>
            </p>
          )}
        </div>
        {error && (
          <p role="alert" className={styles.error}>
            {error}
          </p>
        )}
        {trips && trips.length > 0 && (
          <ul className={styles.trips}>
            {trips.map((t) => (
              <li key={t.id}>
                <div>
                  <strong>{t.title}</strong>
                  <small>
                    {period(t.startDate, t.endDate)}, {t.placeCount}곳
                  </small>
                </div>
                <select
                  aria-label={`${t.title}, 담을 날`}
                  value={days[t.id] ?? ''}
                  onChange={(e) => setDays({ ...days, [t.id]: e.target.value })}
                >
                  <option value="">날짜는 나중에</option>
                  <DayOptions start={t.startDate} count={countDays(t.startDate, t.endDate)} />
                </select>
                {/* 보내는 동안 단추를 끄면 키보드의 위치가 사라져서 aria-disabled로 둔다 */}
                <Button
                  aria-label={`${t.title}에 담기`}
                  aria-disabled={busy}
                  onClick={() => add(t, Number(days[t.id]) || null)}
                >
                  담기
                </Button>
              </li>
            ))}
          </ul>
        )}
        <form className={styles.create} onSubmit={submit} noValidate>
          <h3>새 여행을 만들어 담기</h3>
          <input
            aria-label="새 여행 이름"
            placeholder="새 여행 이름"
            maxLength={20}
            autoComplete="off"
            value={form.title}
            onChange={(e) => change({ title: e.target.value })}
          />
          <div className={styles.dates}>
            <label className={styles.field} htmlFor={`${id}-start`}>
              가는 날
              <input id={`${id}-start`} type="date" value={form.start} onChange={(e) => change({ start: e.target.value })} />
            </label>
            <label className={styles.field} htmlFor={`${id}-end`}>
              <span>
                오는 날 <small>선택</small>
              </span>
              <input id={`${id}-end`} type="date" value={form.end} onChange={(e) => change({ end: e.target.value })} />
            </label>
          </div>
          {canPickDay(length) && (
            <label className={styles.field} htmlFor={`${id}-day`}>
              담을 날
              <select id={`${id}-day`} value={form.day} onChange={(e) => change({ day: e.target.value })}>
                <option value="">날짜는 나중에</option>
                <DayOptions start={form.start} count={length} />
              </select>
            </label>
          )}
          <Button look="ink" type="submit" aria-disabled={busy}>
            만들고 담기
          </Button>
        </form>
      </Dialog>
      {asking && (
        <VisitWarning
          name={place.name}
          warnings={asking.warnings}
          date={asking.day === null ? null : dayOf(asking.trip.startDate, asking.day)}
          closedDays={place.closedDays}
          access={place.status.access}
          onGo={() => add(asking.trip, asking.day, true)}
          onClose={stopAsking}
        />
      )}
    </>
  );
}

const DayOptions = ({ start, count }: { start: string; count: number }) =>
  Array.from({ length: count }, (_, i) => (
    <option key={i} value={i + 1}>
      {i + 1}일, {monthDay(dayOf(start, i + 1))}
    </option>
  ));
