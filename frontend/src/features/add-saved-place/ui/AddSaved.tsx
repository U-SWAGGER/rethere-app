import { useCallback, useEffect, useId, useRef, useState } from 'react';
import type { ReactNode, RefObject } from 'react';
import { Link } from 'react-router';
import { pickList } from '@/entities/list';
import type { SavedPlace } from '@/entities/list';
import type { Access, ClosedDays, TripDetail, VisitState, Warning } from '@/shared/api';
import { dayOf, monthDay, weekday } from '@/shared/lib';
import { Button, Chips, Icon, Notice } from '@/shared/ui';
import { alreadyIn, cannotAdd } from '../model/savedRow';
import { useAddSaved } from '../model/useAddSaved';
import styles from './AddSaved.module.css';

type Ask = {
  name: string;
  warnings: Warning[];
  date: string | null;
  closedDays: ClosedDays | null;
  access: Access;
  onGo: () => void;
  onClose: () => void;
};
type Props = {
  trip: TripDetail;
  reload: () => Promise<void>;
  /** 장소의 상태를 적은 글. 장소 화면을 옮기기 전이라 부르는 쪽이 넘긴다 */
  stat: (place: { visitState: VisitState; access: Access }) => ReactNode;
  /** 쉬는 날이나 사유지, 통제일 때 묻는 창. 위와 같다 */
  warning: (ask: Ask) => ReactNode;
};

// 일정에서 저장한 곳을 보고 바로 담는다 (#298). 한 번에 한 곳씩 담고, 창은 열어 둔다
export default function AddSaved(props: Props) {
  const [open, setOpen] = useState(false);
  const busy = useRef(false);
  return (
    <>
      <Button className={styles.open} onClick={() => setOpen(true)}>
        저장한 곳에서 더하기
      </Button>
      {open && <AddDialog {...props} busy={busy} onClose={() => setOpen(false)} />}
    </>
  );
}

function AddDialog({ trip, reload, stat, warning, busy, onClose }: Props & { busy: RefObject<boolean>; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const id = useId();
  const close = useCallback(() => ref.current?.close(), []);
  const { data, failed, load, day, setDay, days, asking, setAsking, note, adding, add } = useAddSaved(trip, reload, busy, close);
  const [listId, setListId] = useState('');

  useEffect(() => {
    if (!ref.current?.open) ref.current?.showModal();
  }, []);
  // 누른 단추가 사라지면(담을 수 없게 된 곳, 다시 불러오기) 키보드의 위치가 창 밖으로 나간다. 창으로 돌려놓는다
  useEffect(() => {
    if (document.activeElement === document.body) ref.current?.focus({ preventScroll: true });
  }, [data, failed]);

  const picked = data && pickList(data, Number(listId));
  const nameOf = (p?: SavedPlace) => p?.name ?? '볼 수 없는 장소';

  return (
    <>
      <dialog ref={ref} className={styles.dialog} tabIndex={-1} aria-labelledby={`${id}-title`} onClose={onClose}>
        <div className={styles.head}>
          <h2 id={`${id}-title`}>저장한 곳에서 더하기</h2>
          <button type="button" className={styles.close} aria-label="닫기" onClick={close}>
            <Icon name="x" size={22} />
          </button>
        </div>

        {/* 결과는 누른 줄에 보인다. 화면 낭독기에는 늘 있는 이 자리로 알린다 */}
        <p className={styles.live} role="status">
          {note && [note.placeId && nameOf(data?.places.find((p) => p.placeId === note.placeId)), note.text].filter(Boolean).join(', ')}
        </p>

        {failed ? (
          <Notice title="저장한 곳을 불러오지 못했어요" alert action={<Button onClick={load}>다시 불러오기</Button>}>
            인터넷 연결을 확인하고 다시 시도해 주세요.
          </Notice>
        ) : !picked ? (
          <p className={styles.wait}>저장한 곳을 불러오고 있어요.</p>
        ) : data.places.length === 0 ? (
          <Notice title="저장한 곳이 없어요" action={<Link to="/works">작품 둘러보기</Link>}>
            마음에 드는 장소에서 저장을 누르면 여기에서 바로 담을 수 있어요.
          </Notice>
        ) : (
          <>
            {data.lists.length > 1 && (
              <Chips
                label="목록 고르기"
                value={picked.list ? listId : ''}
                onChange={setListId}
                options={data.lists.map((l) => ({
                  value: l.isDefault ? '' : String(l.id),
                  label: `${l.name} ${l.placeIds.length}`,
                }))}
              />
            )}
            <label className={styles.day} htmlFor={`${id}-day`}>
              담을 날
              <select id={`${id}-day`} value={day ?? ''} onChange={(e) => setDay(Number(e.target.value) || null)}>
                <option value="">날짜는 나중에</option>
                {Array.from({ length: days }, (_, i) => {
                  const date = dayOf(trip.startDate, i + 1);
                  return (
                    <option key={i} value={i + 1}>
                      {i + 1}일, {monthDay(date)} {weekday(date)}
                    </option>
                  );
                })}
              </select>
            </label>
            {note && !note.placeId && <p className={styles.error}>{note.text}</p>}
            {picked.places.length === 0 ? (
              <Notice title="이 목록은 비어 있어요">내 기록의 저장한 곳에서 목록에 넣을 수 있어요.</Notice>
            ) : (
              <ul className={styles.list}>
                {picked.places.map((p) => {
                  const refused = cannotAdd(p);
                  const there = alreadyIn(trip.places, p.placeId);
                  return (
                    <li key={p.placeId}>
                      <div>
                        <strong>{nameOf(p)}</strong>
                        {p.visitState && p.access && (
                          <small>{[stat({ visitState: p.visitState, access: p.access }), p.address].filter(Boolean).join(' · ')}</small>
                        )}
                        {there && <small className={styles.there}>{there}</small>}
                        {refused && <small>{refused}</small>}
                        {note?.placeId === p.placeId && <small className={note.error ? styles.error : styles.done}>{note.text}</small>}
                      </div>
                      {/* 보내는 동안 단추를 끄면 키보드의 위치가 사라져서 aria-disabled로 둔다 */}
                      {!refused && (
                        <Button
                          className={styles.add}
                          aria-label={`${nameOf(p)} 담기`}
                          aria-disabled={adding !== undefined}
                          onClick={() => add(p, day)}
                        >
                          {adding === p.placeId ? '담는 중' : '담기'}
                        </Button>
                      )}
                    </li>
                  );
                })}
              </ul>
            )}
          </>
        )}
      </dialog>
      {asking &&
        warning({
          name: nameOf(asking.place),
          warnings: asking.warnings,
          date: asking.day === null ? null : dayOf(trip.startDate, asking.day),
          closedDays: asking.closedDays,
          access: asking.place.access!,
          onGo: () => add(asking.place, asking.day, true),
          onClose: () => setAsking(undefined),
        })}
    </>
  );
}
