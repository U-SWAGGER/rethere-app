import { useEffect, useRef, useState } from 'react';
import { stateText, VisitWarning } from '@/entities/place';
import { hasSpot } from '@/entities/trip';
import { useAuth } from '@/entities/user';
import { AddSaved } from '@/features/add-saved-place';
import { api, ApiError } from '@/shared/api';
import type { TripDetail, TripPlace, Warning } from '@/shared/api';
import { countDays, dayOf, monthDay, weekday } from '@/shared/lib';
import { Button, Icon } from '@/shared/ui';
import { TripRoute } from '@/widgets/trip-route';
import { blank, draftOf, nameOf } from '../model/draft';
import type { Draft, Fields } from '../model/draft';
import { useTripEvents } from '../model/useTripEvents';
import ItemForm from './ItemForm';
import parts from './Parts.module.css';
import PlanRow from './PlanRow';
import styles from './TripPlan.module.css';

// 여행 화면의 "일정". 날짜별로 보고, 촬영지가 아닌 것을 더하고, 고치고, 순서를 바꾼다.
export default function TripPlan({ trip, reload }: { trip: TripDetail; reload: () => Promise<void> }) {
  const { openLogin } = useAuth();
  // 열린 칸을 연 단추의 id. add-{며칠째}나 edit-{담은 것의 번호}다. 한 번에 하나만 연다
  const [open, setOpen] = useState<string>();
  const [asking, setAsking] = useState<{ item: TripPlace; fields: Fields; warnings: Warning[] }>();
  const [error, setError] = useState('');
  const [said, setSaid] = useState('');
  const busy = useRef(false);
  const alert = useRef<HTMLParagraphElement>(null);
  const focusNext = useRef<string[]>([]);
  // 내가 뺀 것. 일행이 뺀 것과 구분한다
  const dropped = useRef(new Set<number>());
  // 적고 있는 칸의 글. 일행이 그 일정을 다른 날로 옮겨 칸이 새로 그려져도 남게 여기에 둔다
  const [draft, setDraft] = useState<Draft>(blank);

  const lost = useTripEvents(trip.id, reload);

  useEffect(() => {
    const id = open?.startsWith('edit-') && Number(open.slice(5));
    if (!id || trip.places.some((p) => p.id === id) || dropped.current.has(id)) return;
    setOpen(undefined);
    setAsking(undefined);
    setError('수정하던 일정을 일행이 뺐어요.');
  }, [open, trip]);

  // 칸이 닫히거나 순서가 바뀌면 키보드의 위치를 누르던 단추로 돌려놓는다. 없거나 못 누르면 그다음 것이다
  useEffect(() => {
    if (!focusNext.current.length) return;
    focusNext.current
      .map((id) => document.getElementById(id) as HTMLButtonElement | null)
      .find((button) => button && !button.disabled)
      ?.focus();
    focusNext.current = [];
  }, [open, trip]);

  // 긴 일정의 아래쪽에서 눌러도 오류가 보이게 한다
  useEffect(() => {
    if (error) alert.current?.scrollIntoView({ block: 'center' });
  }, [error]);

  const days = Array.from({ length: countDays(trip.startDate, trip.endDate) }, (_, i) => i + 1);
  const undated = trip.places.filter((p) => p.day === null);
  const gone = trip.places.filter((p) => p.visitState === 'GONE');
  // 가는 날을 바꿨거나, 담은 뒤에 휴무일이나 통제가 새로 알려진 곳
  const warned = trip.places.filter((p) => p.warnings.length > 0 && !p.warningChecked);

  // request가 false를 주면 서버가 저장하지 않고 다시 물은 것이다
  const run = async (request: () => Promise<unknown>, done: string) => {
    if (busy.current) return false;
    busy.current = true;
    setError('');
    setSaid('');
    try {
      const saved = await request();
      // 저장은 됐다. "저장하지 못했어요"라고 하면 한 번 더 눌러 두 번 담긴다
      await reload().catch(() => setError('저장했지만 바뀐 일정을 불러오지 못했어요. 곧 다시 불러올게요.'));
      if (saved !== false) setSaid(done);
      return saved !== false;
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      // 여러 개 가운데 일부만 저장됐거나, 저장됐는데 답을 못 받았을 수 있다. 서버에 있는 대로 보여준다
      if (status !== 401 && status !== 400) await reload().catch(() => {});
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setError('쓸 수 없는 글이나 날짜예요. 다시 확인해 주세요.');
      else if (status === 404) setError('일행이 먼저 뺀 일정이에요.');
      else if (!status) setError('인터넷이 끊겨 저장하지 못했을 수 있어요. 일정을 확인하고 다시 눌러 주세요.');
      else setError('저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
      return false;
    } finally {
      busy.current = false;
    }
  };

  const each = async (items: TripPlace[], method: string, body?: object) => {
    for (const { id } of items)
      await api(`/api/trips/${trip.id}/places/${id}`, method, body).catch((e) => {
        // 다른 일행이 먼저 뺐으면 그대로 넘어간다
        if (!(e instanceof ApiError && e.status === 404)) throw e;
      });
  };

  const drop = (items: TripPlace[]) => {
    items.forEach((p) => dropped.current.add(p.id));
    return run(() => each(items, 'DELETE'), '일정에서 뺐어요.');
  };

  const start = (id: string, item?: TripPlace) => {
    setDraft(item ? draftOf(item) : blank);
    setOpen(id);
  };

  const close = (item?: TripPlace) => {
    focusNext.current = [open!, `add-${item?.day ?? 1}`];
    setOpen(undefined);
  };

  const patch = (item: TripPlace, body: object, done: string) =>
    run(() => api(`/api/trips/${trip.id}/places/${item.id}`, 'PATCH', body), done);

  // fields에는 바꾼 칸만 있다. 그사이 일행이 다른 칸을 고쳤으면 그것은 남는다
  // 쉬는 날로 옮기면 서버가 고치지 않고 422를 준다. 물어보고 confirmed를 붙여 다시 보낸다
  const edit = async (item: TripPlace, fields: Fields, confirmed = false) => {
    if (!Object.keys(fields).length) return close(item);
    let warnings: Warning[] | undefined;
    const saved = await run(
      () =>
        api(`/api/trips/${trip.id}/places/${item.id}`, 'PATCH', { ...fields, ...(confirmed && { confirmed }) }).catch(
          (e) => {
            if (!(e instanceof ApiError && e.status === 422)) throw e;
            warnings = e.warnings;
            return false;
          },
        ),
      '일정을 수정했어요.',
    );
    if (warnings) setAsking({ item, fields, warnings });
    else if (saved) close(item);
  };

  const move = async (item: TripPlace, order: number, up: boolean) => {
    const buttons = [`up-${item.id}`, `down-${item.id}`];
    focusNext.current = up ? buttons : buttons.reverse();
    if (!(await patch(item, { order }, `${nameOf(item)}, ${order}번째로 옮겼어요.`))) focusNext.current = [];
  };

  const list = (items: TripPlace[]) => (
    <ol className={styles.rows}>
      {items.map((p, i) => (
        <PlanRow
          key={p.id}
          item={p}
          next={items[i + 1]}
          onDrop={() => drop([p])}
          onEdit={() => (open === `edit-${p.id}` ? close(p) : start(`edit-${p.id}`, p))}
          onUp={i > 0 ? () => move(p, i, true) : undefined}
          onDown={i < items.length - 1 ? () => move(p, i + 2, false) : undefined}
        >
          {open === `edit-${p.id}` && (
            <ItemForm
              item={p}
              trip={trip}
              draft={draft}
              onChange={setDraft}
              onSave={(fields) => edit(p, fields)}
              onClose={() => close(p)}
              onDrop={async () => {
                if (await drop([p])) close(p);
              }}
            />
          )}
        </PlanRow>
      ))}
    </ol>
  );
  const map = trip.places.some(hasSpot);

  return (
    <div className={styles.columns} data-map={map}>
      {map && (
        <div className={styles.side}>
          <TripRoute places={trip.places} days={days} />
        </div>
      )}
      <div className={styles.days}>
        {gone.length > 0 && (
          <div className={styles.news}>
            <div>
              <strong>
                {gone.map((p) => p.name).join(', ')}
                {gone.length > 1 && ' 등'}, 지금은 없어진 촬영지예요
              </strong>
              <p>일정에서 빼고 가까운 곳을 넣어 보세요.</p>
            </div>
            <button type="button" className={parts.text} onClick={() => drop(gone)}>
              일정에서 빼기
            </button>
          </div>
        )}
        {warned.length > 0 && (
          <div className={styles.news}>
            <div>
              <strong>가기 전에 확인할 곳이 있어요</strong>
              <ul>
                {warned.map((p) => (
                  <li key={p.id}>
                    {p.name}:{' '}
                    {[
                      p.warnings.includes('CLOSED') && `${monthDay(p.date!)} ${weekday(p.date!)}은 쉬는 날이에요`,
                      p.warnings.includes('RESTRICTED') && (p.access === '통제' ? '통제 중이에요' : '사유지예요'),
                    ]
                      .filter(Boolean)
                      .join(', ')}
                  </li>
                ))}
              </ul>
            </div>
            <button
              type="button"
              className={parts.text}
              onClick={() => run(() => each(warned, 'PATCH', { confirmed: true }), '확인했다고 적었어요.')}
            >
              그대로 두기
            </button>
          </div>
        )}
        {error && (
          <p ref={alert} role="alert" className={parts.error}>
            {error}
          </p>
        )}
        {/* 줄이 생기면 단추가 밀려 잘못 누른다. 바뀐 일정이 바로 보이므로 화면 읽기 프로그램에만 알린다 */}
        <p role="status" className={parts.live}>
          {said}
        </p>
        <p role="status" className={lost ? styles.lost : parts.live}>
          {lost && '연결이 끊겨 일행이 고친 것이 안 보일 수 있어요. 다시 연결하고 있어요.'}
        </p>
        <AddSaved trip={trip} reload={reload} stat={stateText} warning={(ask) => <VisitWarning {...ask} />} />
        {days.map((day) => {
          const items = trip.places.filter((p) => p.day === day);
          const date = dayOf(trip.startDate, day);
          return (
            <section key={day} aria-labelledby={`day-${day}`}>
              <h2 id={`day-${day}`}>
                {day}일{' '}
                <small>
                  {monthDay(date)} {weekday(date)}
                </small>
              </h2>
              {items.length ? list(items) : <p className={styles.empty}>아직 비어 있어요.</p>}
              {open === `add-${day}` ? (
                <ItemForm
                  trip={trip}
                  draft={draft}
                  onChange={setDraft}
                  onClose={() => close()}
                  onSave={async (body) => {
                    if (await run(() => api(`/api/trips/${trip.id}/places`, 'POST', { ...body, day }), '일정에 더했어요.'))
                      close();
                  }}
                />
              ) : (
                <Button id={`add-${day}`} className={styles.add} onClick={() => start(`add-${day}`)}>
                  <Icon name="plus" size={17} />
                  {day}일 일정 추가
                </Button>
              )}
            </section>
          );
        })}
        {undated.length > 0 && (
          <section aria-labelledby="day-none">
            <h2 id="day-none">날짜를 안 정한 곳</h2>
            {list(undated)}
          </section>
        )}
        <p className={parts.hint}>저장하지 않은 촬영지는 장소 화면의 "여행에 담기"로 담아요.</p>
      </div>
      {asking && (
        <VisitWarning
          name={nameOf(asking.item)}
          warnings={asking.warnings}
          date={asking.fields.day ? dayOf(trip.startDate, asking.fields.day) : null}
          closedDays={asking.item.closedDays}
          access={asking.item.access!}
          onGo={() => edit(asking.item, asking.fields, true)}
          onClose={() => setAsking(undefined)}
        />
      )}
    </div>
  );
}
