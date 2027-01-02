import { useId, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { stateText, VisitWarning } from '@/entities/place';
import { useAsMember } from '@/entities/user';
import type { WorkDetail } from '@/shared/api';
import { Button, ButtonLink, Dialog, Icon } from '@/shared/ui';
import { blockedReason } from '../model/tripPick';
import { useMakeTrip } from '../model/useMakeTrip';
import styles from './MakeTrip.module.css';

// "여행 만들기" 단추와 창. 담을 수 있는 곳이 하나도 없으면 보이지 않는다
export default function MakeTrip({ work }: { work: WorkDetail }) {
  const asMember = useAsMember();
  const [open, setOpen] = useState(false);
  if (work.places.every(blockedReason)) return null;
  return (
    <>
      <Button className={styles.open} onClick={() => asMember(() => setOpen(true), '여행을 만들려면')}>
        <Icon name="route" size={19} stroke={1.6} />
        여행 만들기
      </Button>
      {open && <MakeDialog work={work} onClose={() => setOpen(false)} />}
    </>
  );
}

function MakeDialog({ work, onClose }: { work: WorkDetail; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const agreed = useRef(false);
  const id = useId();
  const { form, change, picked, toggle, submit, retry, asking, answer, trip, left, error, busy } = useMakeTrip(work.places, () =>
    ref.current?.close(),
  );
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    submit();
  };
  const alert = error && (
    <p role="alert" className={styles.error}>
      {error}
    </p>
  );

  return (
    <>
      <Dialog ref={ref} title="여행 만들기" sub={`${work.title} 촬영지에서 갈 곳을 골라요`} onClose={onClose}>
        {trip && left.length > 0 ? (
          <div className={styles.left}>
            <div role="alert">
              <p>‘{trip.title}’ 여행은 만들었지만 {left.length}곳을 담지 못했어요.</p>
              <ul>
                {left.map((p) => (
                  <li key={p.id}>{p.name}</li>
                ))}
              </ul>
            </div>
            {alert}
            <div className={styles.pair}>
              {/* 보내는 동안 단추를 끄면 키보드의 위치가 사라져서 aria-disabled로 둔다 */}
              <Button look="ink" aria-disabled={busy} onClick={retry}>
                다시 담기
              </Button>
              <ButtonLink to={`/trips/${trip.id}`}>여행 보기</ButtonLink>
            </div>
          </div>
        ) : (
          <form className={styles.form} onSubmit={onSubmit} noValidate>
            <label htmlFor={`${id}-title`}>
              여행 이름
              <input
                id={`${id}-title`}
                maxLength={20}
                autoComplete="off"
                placeholder="20자까지"
                value={form.title}
                onChange={(e) => change({ title: e.target.value })}
              />
            </label>
            <div className={styles.dates}>
              <label htmlFor={`${id}-start`}>
                가는 날
                <input id={`${id}-start`} type="date" value={form.start} onChange={(e) => change({ start: e.target.value })} />
              </label>
              <label htmlFor={`${id}-end`}>
                <span>
                  오는 날 <small>선택</small>
                </span>
                <input id={`${id}-end`} type="date" value={form.end} onChange={(e) => change({ end: e.target.value })} />
              </label>
            </div>
            <fieldset>
              <legend>
                갈 곳 <small role="status">{picked.size}곳 골랐어요</small>
              </legend>
              <p>날짜와 순서는 여행에서 정할 수 있어요.</p>
              <ul>
                {work.places.map((p) => {
                  const blocked = blockedReason(p);
                  return (
                    <li key={p.id}>
                      <label data-off={!!blocked}>
                        <input type="checkbox" checked={picked.has(p.id)} disabled={!!blocked} onChange={() => toggle(p.id)} />
                        <span>
                          {p.name}
                          <small>{blocked ?? stateText(p)}</small>
                        </span>
                      </label>
                    </li>
                  );
                })}
              </ul>
            </fieldset>
            {alert}
            <Button look="ink" type="submit" aria-disabled={busy}>
              {busy ? '만들고 있어요' : '여행 만들기'}
            </Button>
          </form>
        )}
      </Dialog>
      {asking && (
        <VisitWarning
          key={asking.id}
          name={asking.name}
          warnings={['RESTRICTED']}
          date={null}
          closedDays={null}
          access={asking.access}
          onGo={() => {
            agreed.current = true;
          }}
          onClose={() => {
            // 어느 쪽을 골라도 창이 닫힌 뒤에 부른다
            const yes = agreed.current;
            agreed.current = false;
            answer(yes);
          }}
        />
      )}
    </>
  );
}
