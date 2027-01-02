import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router';
import { useMember } from '@/entities/user';
import type { Trip } from '@/shared/api';
import { Button, ConfirmDialog, Icon } from '@/shared/ui';
import { LoadTrip } from '@/widgets/trip-frame';
import type { Field } from '../model/tripForm';
import { useTripForm } from '../model/useTripForm';
import styles from './TripForm.module.css';

/** 여행 만들기 */
export function TripNew() {
  return useMember() && <TripForm />;
}

/** 여행 수정. 일행이면 누구나 고치고, 지우기는 만든 사람만 한다 */
export function TripEdit() {
  return <LoadTrip>{(trip) => <TripForm key={trip.id} trip={trip} />}</LoadTrip>;
}

function TripForm({ trip }: { trip?: Trip }) {
  const { form, change, error, busy, save, remove } = useTripForm(trip);
  const [asking, setAsking] = useState(false);
  const id = useId();
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    save();
  };
  // 틀린 칸과 까닭을 화면 낭독기에서도 잇는다
  const wrong = (field: Field) => error?.field === field && { 'aria-invalid': true, 'aria-describedby': `${id}-error` };
  const name = trip ? '여행 수정' : '새 여행';

  return (
    <div className={styles.page}>
      <title>{`${name} | Re:There`}</title>
      <meta name="robots" content="noindex" />
      <Link to={trip ? `/trips/${trip.id}` : '/records/trips'} className={styles.back}>
        <Icon name="chevron-left" size={18} />
        <span>{trip ? trip.title : '내 여행'}</span>
      </Link>
      <h1>{trip ? '여행 수정' : '어떤 여행인가요?'}</h1>
      <p className={styles.lead}>
        {trip
          ? '날짜를 줄이면 남는 장소는 “날짜를 안 정한 곳”으로 옮겨져요.'
          : '이름과 가는 날만 정하면 돼요. 장소는 나중에 담아도 돼요.'}
      </p>
      <form className={styles.form} onSubmit={onSubmit} noValidate>
        <label htmlFor={`${id}-title`}>
          <span>
            여행 이름 <small>{form.title.length}/20</small>
          </span>
          <input
            id={`${id}-title`}
            maxLength={20}
            autoComplete="off"
            placeholder="예: 영월 주말 여행"
            value={form.title}
            onChange={(e) => change({ title: e.target.value })}
            {...wrong('title')}
          />
        </label>
        <div className={styles.dates}>
          <label htmlFor={`${id}-start`}>
            가는 날
            <input
              id={`${id}-start`}
              type="date"
              value={form.start}
              onChange={(e) => change({ start: e.target.value })}
              {...wrong('start')}
            />
          </label>
          <label htmlFor={`${id}-end`}>
            <span>
              오는 날 <small>비우면 하루 여행이에요</small>
            </span>
            <input
              id={`${id}-end`}
              type="date"
              min={form.start}
              value={form.end}
              onChange={(e) => change({ end: e.target.value })}
              {...wrong('end')}
            />
          </label>
        </div>
        {error && (
          <p role="alert" id={`${id}-error`} className={styles.error}>
            {error.text}
          </p>
        )}
        {/* 보내는 동안 단추를 끄면 키보드의 위치가 사라져서 aria-disabled로 둔다 */}
        <Button look="ink" type="submit" aria-disabled={busy}>
          {trip ? '저장' : '여행 만들기'}
        </Button>
      </form>
      {trip?.owner && (
        <div className={styles.remove}>
          <p>여행을 지우면 일행도 볼 수 없어요. 30일 안에는 되살릴 수 있어요.</p>
          <Button aria-disabled={busy} onClick={() => !busy && setAsking(true)}>
            여행 지우기
          </Button>
        </div>
      )}
      {asking && (
        <ConfirmDialog
          title="여행을 지울까요?"
          text="일행 모두에게서 정산과 메모가 사라져요. 30일 안에는 되살릴 수 있어요."
          action="지우기"
          onConfirm={remove}
          onClose={() => setAsking(false)}
        />
      )}
    </div>
  );
}
