import { useEffect, useRef, useState } from 'react';
import type { FormEvent, ReactNode } from 'react';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { TripDetail, TripPlace, Warning } from '../api';
import { useAuth } from '../auth';
import { closedDaysText } from '../closedDays';
import { countDays, dayOf, monthDay, weekday } from '../dates';
import { distanceKm, hasSpot } from '../route';
import { useTripEvents } from '../useTripEvents';
import { stateText } from '../visitState';
import TripRoute from './TripRoute';
import VisitWarning from './VisitWarning';
import { AddSaved } from '@/features/add-saved-place';

const KIND = { LODGING: '숙소', MEAL: '식사', ETC: '기타' } as const;
type Kind = keyof typeof KIND;
const NAME_MAX = 30;
const MEMO_MAX = 60;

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
    <ol className="pl">
      {items.map((p, i) => (
        <Row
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
        </Row>
      ))}
    </ol>
  );

  return (
    <div className={trip.places.some(hasSpot) ? 'split plg' : 'plg'}>
      <div>
        {gone.length > 0 && (
          <div className="und" style={{ margin: '0 0 24px', padding: '12px 20px' }}>
            <span style={{ minWidth: '0' }}>
              <strong style={{ fontWeight: '700' }}>
                {gone.map((p) => p.name).join(', ')}
                {gone.length > 1 && ' 등'}, 지금은 없어진 촬영지예요
              </strong>
              <span style={{ display: 'block' }}>일정에서 빼고 가까운 곳을 넣어 보세요.</span>
            </span>
            <button type="button" className="txt" style={{ flex: 'none', fontSize: '15px' }} onClick={() => drop(gone)}>
              일정에서 빼기
            </button>
          </div>
        )}
        {warned.length > 0 && (
          <div className="und" style={{ margin: '0 0 24px', padding: '12px 20px' }}>
            <div style={{ minWidth: '0', overflowWrap: 'anywhere' }}>
              <strong style={{ fontWeight: '700' }}>가기 전에 확인할 곳이 있어요</strong>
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
              className="txt"
              style={{ flex: 'none', fontSize: '15px' }}
              onClick={() => run(() => each(warned, 'PATCH', { confirmed: true }), '확인했다고 적었어요.')}
            >
              그대로 두기
            </button>
          </div>
        )}
        {error && (
          <p ref={alert} role="alert" className="bad" style={{ marginBottom: '20px' }}>
            {error}
          </p>
        )}
        {/* 줄이 생기면 단추가 밀려 잘못 누른다. 바뀐 일정이 바로 보이므로 화면 읽기 프로그램에만 알린다 */}
        <p role="status" className="sr">
          {said}
        </p>
        <p role="status" className={lost ? 'lost' : 'sr'}>
          {lost && '연결이 끊겨 일행이 고친 것이 안 보일 수 있어요. 다시 연결하고 있어요.'}
        </p>
        <AddSaved trip={trip} reload={reload} stat={stateText} warning={(ask) => <VisitWarning {...ask} />} />
        {days.map((day) => {
          const items = trip.places.filter((p) => p.day === day);
          const date = dayOf(trip.startDate, day);
          return (
            <section key={day} className="dy" aria-labelledby={`day-${day}`}>
              <div className="dyh">
                <h2 className="h2" id={`day-${day}`} style={{ fontSize: '23px' }}>
                  {day}일
                </h2>
                <span className="sub" style={{ fontSize: '15px' }}>
                  {monthDay(date)} {weekday(date)}
                </span>
              </div>
              {items.length ? (
                list(items)
              ) : (
                <p className="sub" style={{ padding: '18px 0' }}>
                  아직 비어 있어요.
                </p>
              )}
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
                <button
                  type="button"
                  id={`add-${day}`}
                  className="btn sec2"
                  style={{ marginTop: '14px' }}
                  onClick={() => start(`add-${day}`)}
                >
                  <svg
                    width="18"
                    height="18"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.8"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M12 5v14M5 12h14" />
                  </svg>
                  {day}일 일정 추가
                </button>
              )}
            </section>
          );
        })}
        {undated.length > 0 && (
          <section className="dy" aria-labelledby="day-none">
            <div className="dyh">
              <h2 className="h2" id="day-none" style={{ fontSize: '23px' }}>
                날짜를 안 정한 곳
              </h2>
            </div>
            {list(undated)}
          </section>
        )}
        <p className="cap">저장하지 않은 촬영지는 장소 화면의 "여행에 담기"로 담아요.</p>
      </div>
      {trip.places.some(hasSpot) && <TripRoute places={trip.places} days={days} />}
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

const nameOf = (item: TripPlace) => (item.hidden ? '볼 수 없는 장소' : item.name!);

function Row({
  item,
  next,
  onDrop,
  onEdit,
  onUp,
  onDown,
  children,
}: {
  item: TripPlace;
  next?: TripPlace;
  onDrop: () => void;
  onEdit: () => void;
  onUp?: () => void;
  onDown?: () => void;
  children: ReactNode;
}) {
  const gap = item.day !== null && next && hasSpot(item) && hasSpot(next) ? distanceKm(item, next) : 0;
  return (
    <li data-s={item.visitState === 'GONE' ? 'gone' : undefined}>
      <span className="tmm">{item.time ?? '미정'}</span>
      <div className="plb">
        <div className="plr">
          <div style={{ flex: '1', minWidth: '0', overflowWrap: 'anywhere' }}>
            {item.hidden ? (
              <strong className="pln" style={{ color: 'var(--muted)' }}>
                볼 수 없는 장소
              </strong>
            ) : item.kind === 'PLACE' ? (
              <>
                <Link className="pln" to={`/places/${item.placeId}`}>
                  {item.name}
                </Link>
                <span className="cap" style={{ display: 'block' }}>
                  {stateText({ visitState: item.visitState!, access: item.access! })}
                </span>
                {item.visitState !== 'GONE' && (
                  <span className="cap" style={{ display: 'block' }}>
                    {item.closedDays ? `쉬는 날: ${closedDaysText(item.closedDays)}` : '휴무일 정보 없음'}
                  </span>
                )}
                {item.warnings.includes('CLOSED') && (
                  <span className="bad" style={{ display: 'block' }}>
                    이날은 쉬는 날이에요
                  </span>
                )}
              </>
            ) : (
              <>
                <strong className="pln">{item.name}</strong>
                <span className="cap" style={{ display: 'block' }}>
                  {KIND[item.kind]}
                </span>
              </>
            )}
            {item.memo && <p style={{ marginTop: '4px', fontSize: '15px' }}>{item.memo}</p>}
          </div>
          <div className="pla">
            <MoveButton id={`up-${item.id}`} label={`${nameOf(item)}, 위로`} path="M12 19V5M6 11l6-6 6 6" onClick={onUp} />
            <MoveButton
              id={`down-${item.id}`}
              label={`${nameOf(item)}, 아래로`}
              path="M12 5v14M6 13l6 6 6-6"
              onClick={onDown}
            />
            {item.hidden ? (
              <button type="button" className="txt" onClick={onDrop}>
                일정에서 빼기
              </button>
            ) : (
              <button
                type="button"
                id={`edit-${item.id}`}
                className="txt"
                aria-label={`${nameOf(item)} 수정`}
                aria-expanded={!!children}
                onClick={onEdit}
              >
                수정
              </button>
            )}
          </div>
        </div>
        {children && <div style={{ paddingBottom: '18px' }}>{children}</div>}
        {gap >= 0.05 && (
          <p className="cap plgap">
            {next!.name}까지 직선거리 {gap.toFixed(1)}km
          </p>
        )}
      </div>
    </li>
  );
}

// 끌어서 옮기는 방법은 디자인이 정해지면 더한다. 이 단추는 키보드로도 누를 수 있다
function MoveButton({ id, label, path, onClick }: { id: string; label: string; path: string; onClick?: () => void }) {
  return (
    <button type="button" id={id} className="ib" aria-label={label} disabled={!onClick} onClick={onClick}>
      <svg
        width="18"
        height="18"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d={path} />
      </svg>
    </button>
  );
}

type Fields = { name?: string; kind?: Kind; day?: number | null; time?: string | null; memo?: string | null };

// 적고 있는 글. first는 칸을 열었을 때의 값이고, 저장할 때 이것과 달라진 칸만 보낸다
type Draft = { name: string; kind?: Kind; day: number | null; time: string; memo: string; first?: Fields };
const blank: Draft = { name: '', day: null, time: '', memo: '' };
const draftOf = ({ name, kind, day, time, memo }: TripPlace): Draft => {
  const own = kind === 'PLACE' ? undefined : { name: name!, kind };
  return { name: '', ...own, day, time: time ?? '', memo: memo ?? '', first: { ...own, day, time, memo } };
};

// 담은 것을 적거나 고치는 칸. item이 없으면 촬영지가 아닌 것을 새로 적는다. 촬영지의 이름과 종류는 고치지 않는다
function ItemForm({
  item,
  trip,
  draft,
  onChange,
  onSave,
  onClose,
  onDrop,
}: {
  item?: TripPlace;
  trip: TripDetail;
  draft: Draft;
  onChange: (draft: Draft) => void;
  onSave: (fields: Fields) => void;
  onClose: () => void;
  onDrop?: () => void;
}) {
  const isPlace = item?.kind === 'PLACE';
  const { name, kind, day, time, memo, first } = draft;
  const set = (part: Partial<Draft>) => onChange({ ...draft, ...part });
  const [error, setError] = useState('');

  const save = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!isPlace && !name.trim()) return setError('할 일이나 장소를 적어 주세요.');
    if (!isPlace && !kind) return setError('숙소, 식사, 기타 가운데 하나를 골라 주세요.');
    // 덜 적은 시간은 빈 값으로 읽힌다. 그대로 두면 적어 둔 시간이 말없이 지워진다
    if (e.currentTarget.querySelector<HTMLInputElement>('#pat')!.validity.badInput)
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
    <form className="box paf" onSubmit={save} noValidate>
      <div className={isPlace ? 'paf1 paf2' : 'paf1'}>
        {!isPlace && (
          <div>
            <label className="lab" htmlFor="pan">
              할 일이나 장소
            </label>
            <input
              id="pan"
              className="fld"
              maxLength={NAME_MAX}
              autoComplete="off"
              autoFocus
              value={name}
              onChange={(e) => set({ name: e.target.value })}
              placeholder="예: 점심"
            />
          </div>
        )}
        {item && (
          <div style={isPlace ? undefined : { gridRow: '2' }}>
            <label className="lab" htmlFor="pad">
              날짜
            </label>
            <select
              id="pad"
              className="sel"
              style={{ width: '100%' }}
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
        <div>
          <label className="lab" htmlFor="pat">
            시간 <span className="cap">선택</span>
          </label>
          <input id="pat" type="time" className="fld" value={time} onChange={(e) => set({ time: e.target.value })} />
        </div>
      </div>
      {!isPlace && (
        <div role="group" aria-labelledby="pak">
          <span className="lab" id="pak">
            종류
          </span>
          <div className="chips">
            {(Object.keys(KIND) as Kind[]).map((k) => (
              <button key={k} type="button" className="chip" aria-pressed={k === kind} onClick={() => set({ kind: k })}>
                {KIND[k]}
              </button>
            ))}
          </div>
        </div>
      )}
      <div>
        <label className="lab" htmlFor="pam">
          메모 <span className="cap">선택{isPlace && '. 보기 링크를 받은 사람에게도 보여요'}</span>
        </label>
        <input
          id="pam"
          className="fld"
          maxLength={MEMO_MAX}
          autoComplete="off"
          value={memo}
          onChange={(e) => set({ memo: e.target.value })}
          placeholder="예: 표 먼저 끊기"
        />
      </div>
      {error && (
        <p role="alert" className="bad">
          {error}
        </p>
      )}
      <div style={{ display: 'flex', gap: '8px' }}>
        <button className="btn sec2" type="submit">
          {item ? '저장' : '추가'}
        </button>
        <button className="txt" type="button" style={{ padding: '0 14px' }} onClick={onClose}>
          닫기
        </button>
        {onDrop && (
          <button className="txt" type="button" style={{ marginLeft: 'auto' }} onClick={onDrop}>
            일정에서 빼기
          </button>
        )}
      </div>
    </form>
  );
}
