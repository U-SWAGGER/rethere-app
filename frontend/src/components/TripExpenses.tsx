import { useCallback, useEffect, useRef, useState } from 'react';
import type { ChangeEvent, FormEvent } from 'react';
import { flushSync } from 'react-dom';
import { Link } from 'react-router';
import { api, ApiError } from '../api';
import type { Expense, TripMember } from '../api';
import { useAuth } from '../auth';
import { monthDay } from '../dates';
import { amountOf, amountText, changes, EMPTY, problem, toBody, toForm } from '../expense';
import type { ExpenseForm } from '../expense';
import { notice, won } from '../settlement';
import type { Cost } from './TripCosts';

const ICON = {
  width: '20',
  height: '20',
  viewBox: '0 0 24 24',
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: '1.8',
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  'aria-hidden': true,
} as const;

/** 항목 아래의 작은 글. 적은 것만 나온다 */
const detail = (e: Expense) =>
  [e.payerName && `${e.payerName} 결제`, e.spentOn && monthDay(e.spentOn), e.memo].filter(Boolean).join(', ');

// 여행 화면의 "여행 정산". 일행이면 누가 적었든 더하고 고치고 지운다. 여행이 바뀌면 적던 글이 섞이지 않게 key에 여행 번호를 준다
// onChange는 지출이 바뀌었거나 바뀌었을 수 있을 때 부른다. cost는 그 뒤에 새로 받은 것이고, 받는 동안(loading)은 옛 금액이다
export default function TripExpenses(props: { tripId: number; cost?: Cost; loading: boolean; onChange: () => void }) {
  const { tripId, cost, loading, onChange } = props;
  const { openLogin } = useAuth();
  const [items, setItems] = useState<Expense[]>();
  const [members, setMembers] = useState<TripMember[]>([]);
  const [form, setForm] = useState(EMPTY);
  const [more, setMore] = useState(false);
  const [editing, setEditing] = useState<{ before: Expense; form: ExpenseForm }>();
  // 방금 지운 지출. 다른 것을 더하거나 고치거나 지우면 되돌릴 수 없다
  const [removed, setRemoved] = useState<Expense>();
  const [error, setError] = useState<{ text: string; at: 'list' | 'add' | 'edit' }>();
  const busy = useRef(false);
  const title = useRef<HTMLHeadingElement>(null);
  const first = useRef<HTMLInputElement>(null);
  const edited = useRef<number>(undefined);
  const url = `/api/trips/${tripId}/expenses`;

  const load = useCallback(async (first = false) => {
    const [expenses, people] = await Promise.all([
      api<{ items: Expense[] }>(url),
      api<TripMember[]>(`/api/trips/${tripId}/members`),
    ]);
    // 처음에는 cost가 먼저 왔으면 그대로 둔다
    setItems((list) => (first && list) || expenses.items);
    setMembers(people);
  }, [url, tripId]);

  useEffect(() => {
    load(true).catch(() => setError({ at: 'list', text: '지출을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.' }));
  }, [load]);

  // 다른 일행이 바꾼 지출도 보여준다. 옛 목록 아래에 새로 계산한 보낼 돈이 나오지 않게 한다 (docs/18)
  useEffect(() => {
    if (cost) setItems(cost.items);
  }, [cost]);

  // 고치는 칸이 닫히면 키보드의 위치를 연필 단추로 돌려놓는다
  useEffect(() => {
    if (editing || edited.current === undefined) return;
    document.getElementById(`expense-edit-${edited.current}`)?.focus();
    edited.current = undefined;
  }, [editing]);

  /** 저장했으면 참이다. 실패하면 목록을 새로 불러온다. 응답만 못 받고 저장된 것을 모르고 또 적지 않게 한다 */
  const save = async (at: 'list' | 'add' | 'edit', request: () => Promise<void>, on400?: () => void) => {
    if (busy.current) return;
    busy.current = true;
    setError(undefined);
    try {
      await request();
      onChange();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) return openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      const loaded = await load().then(
        () => true,
        (again) => {
          // 여행이 지워졌거나, 내가 더는 일행이 아니다
          if (again instanceof ApiError && again.status === 404) setItems(undefined);
          return false;
        },
      );
      onChange();
      if (status === 404) {
        setEditing(undefined);
        setError({
          at: 'list',
          text: loaded ? '그사이 지워진 지출이에요. 목록을 새로 불러왔어요.' : '이 여행의 지출을 볼 수 없어요.',
        });
      } else if (status === 400 && on400) on400();
      else if (status === 400)
        setError({ at, text: '저장할 수 없는 글이나 날짜이거나, 그사이 정산에서 빠진 사람이에요. 다시 확인해 주세요.' });
      else setError({ at, text: '저장했는지 확인하지 못했어요. 목록에 없으면 다시 눌러 주세요.' });
    } finally {
      busy.current = false;
    }
  };

  /** 적은 값에 문제가 있으면 알리고 참을 준다 */
  const stop = (e: FormEvent<HTMLFormElement>, at: 'add' | 'edit', values: ExpenseForm) => {
    e.preventDefault();
    // 날짜를 적다 말면 브라우저가 빈 값을 준다. 그대로 두면 날짜 없이 저장된다
    const text = problem(values) || (e.currentTarget.querySelector('input:invalid') ? '날짜를 다시 확인해 주세요.' : '');
    if (text) setError({ at, text });
    return !!text;
  };

  // 저장하는 사이에 새로 받은 목록에 이미 들어 있을 수 있다
  const put = (saved: Expense) => setItems((list) => [saved, ...(list ?? []).filter((x) => x.id !== saved.id)]);

  const add = (e: FormEvent<HTMLFormElement>) => {
    if (stop(e, 'add', form)) return;
    void save('add', async () => {
      const saved = await api<Expense>(url, 'POST', toBody(form));
      put(saved);
      setForm(EMPTY);
      setRemoved(undefined);
      first.current?.focus();
    });
  };

  const close = () => {
    edited.current = editing?.before.id;
    setEditing(undefined);
    setError(undefined);
  };

  const edit = (e: FormEvent<HTMLFormElement>) => {
    const { before, form: values } = editing!;
    if (stop(e, 'edit', values)) return;
    const body = changes(before, values);
    if (!Object.keys(body).length) return close();
    void save('edit', async () => {
      const saved = await api<Expense>(`${url}/${before.id}`, 'PATCH', body);
      setItems((list) => list?.map((x) => (x.id === saved.id ? saved : x)));
      close();
    });
  };

  const remove = (expense: Expense) =>
    save('list', async () => {
      await api(`${url}/${expense.id}`, 'DELETE');
      setItems((list) => list?.filter((x) => x.id !== expense.id));
      setRemoved(expense);
      title.current?.focus();
    });

  // 같은 내용으로 다시 적는다. 번호가 새로 생겨 맨 앞에 온다 (docs/18)
  const undo = (expense: Expense) =>
    save(
      'list',
      async () => {
        const saved = await api<Expense>(url, 'POST', toBody(toForm(expense)));
        put(saved);
        setRemoved(undefined);
        title.current?.focus();
      },
      () => {
        // 그사이 낸 사람이 정산에서 빠졌다. 적는 칸에 옮겨 두고 다시 고르게 한다
        setForm({ ...toForm(expense), payer: '' });
        setMore(true);
        setRemoved(undefined);
        setError({ at: 'add', text: '낸 사람이 정산에서 빠져서 그대로 되돌릴 수 없어요. 낸 사람을 다시 고르고 추가해 주세요.' });
        first.current?.focus();
      },
    );

  const alert = (at: 'list' | 'add' | 'edit') =>
    error?.at === at && (
      <p role="alert" className="bad" style={{ marginTop: '10px', fontSize: '15px' }}>
        {error.text}
      </p>
    );

  return (
    <section className="tpb" aria-labelledby="expense-title">
      <h2 className="h2" id="expense-title" ref={title} tabIndex={-1}>
        여행 정산
      </h2>
      {alert('list')}
      {items && (
        <>
          <div aria-live="polite">
            <p className="tot">
              <b>{items.reduce((sum, x) => sum + x.amount, 0).toLocaleString('ko-KR')}</b>
              <span>원</span>
            </p>
            <p className="cap">총 지출, {items.length}건</p>
          </div>
          <form onSubmit={add} noValidate>
            <div className="xin">
              <div>
                <label className="lab" htmlFor="xn">
                  지출 항목
                </label>
                <input
                  id="xn"
                  ref={first}
                  className="fld"
                  maxLength={30}
                  autoComplete="off"
                  aria-invalid={error?.at === 'add' && !form.name.trim()}
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                  placeholder="예: 점심"
                />
              </div>
              <Amount
                id="xa"
                invalid={error?.at === 'add' && !amountOf(form)}
                value={form.amount}
                onChange={(amount) => setForm({ ...form, amount })}
              />
              <button className="btn sec2" type="submit">
                추가
              </button>
            </div>
            {alert('add')}
            <button
              type="button"
              className="txt"
              style={{ marginTop: '6px', fontSize: '15px' }}
              aria-expanded={more}
              onClick={() => setMore(!more)}
            >
              낸 사람, 날짜, 메모도 적기
              <svg {...ICON} width="18" height="18" style={more ? { transform: 'rotate(180deg)' } : undefined}>
                <path d="M6 9.500l6 6 6-6" />
              </svg>
            </button>
            {more && (
              <div style={{ padding: '6px 0 12px' }}>
                <Extra id="xo" form={form} members={members} onChange={setForm} />
              </div>
            )}
          </form>
          {items.length > 0 ? (
            <ul className="xl">
              {items.map((x) => (
                <li key={x.id}>
                  {editing?.before.id === x.id ? (
                    <form className="xed" onSubmit={edit} noValidate>
                      <div className="xop">
                        <div>
                          <label className="lab" htmlFor="xen">
                            지출 항목
                          </label>
                          <input
                            id="xen"
                            className="fld"
                            maxLength={30}
                            autoComplete="off"
                            autoFocus
                            aria-invalid={error?.at === 'edit' && !editing.form.name.trim()}
                            value={editing.form.name}
                            onChange={(e) => setEditing({ ...editing, form: { ...editing.form, name: e.target.value } })}
                          />
                        </div>
                        <Amount
                          id="xea"
                          invalid={error?.at === 'edit' && !amountOf(editing.form)}
                          value={editing.form.amount}
                          onChange={(amount) => setEditing({ ...editing, form: { ...editing.form, amount } })}
                        />
                      </div>
                      <Extra
                        id="xe"
                        form={editing.form}
                        members={members}
                        onChange={(next) => setEditing({ ...editing, form: next })}
                      />
                      {alert('edit')}
                      <div style={{ display: 'flex', gap: '8px' }}>
                        <button className="btn sec2" type="submit">
                          저장
                        </button>
                        <button className="txt" type="button" style={{ padding: '0 14px' }} onClick={close}>
                          취소
                        </button>
                      </div>
                    </form>
                  ) : (
                    <div className="xr">
                      <div>
                        <strong style={{ fontWeight: '600' }}>{x.name}</strong>
                        {detail(x) && (
                          <span className="cap" style={{ display: 'block' }}>
                            {detail(x)}
                          </span>
                        )}
                      </div>
                      <span className="xra">
                        <b>{x.amount.toLocaleString('ko-KR')}원</b>
                        <button
                          type="button"
                          id={`expense-edit-${x.id}`}
                          className="ib"
                          aria-label={`${x.name} 고치기`}
                          onClick={() => {
                            setEditing({ before: x, form: toForm(x) });
                            setRemoved(undefined);
                            setError(undefined);
                          }}
                        >
                          <svg {...ICON}>
                            <path d="M4.500 19.500l.9-4L16 4.900a1.900 1.900 0 0 1 2.700 0l.4.4a1.900 1.900 0 0 1 0 2.700L8.500 18.600ZM14 7l3 3" />
                          </svg>
                        </button>
                        <button type="button" className="ib" aria-label={`${x.name} 지우기`} onClick={() => remove(x)}>
                          <svg {...ICON}>
                            <path d="M5 7h14M9.500 7V4.800h5V7M7 7l.8 12.200h8.400L17 7M10.300 10.500v5.500M13.700 10.500v5.500" />
                          </svg>
                        </button>
                      </span>
                    </div>
                  )}
                </li>
              ))}
            </ul>
          ) : (
            <div className="empty" style={{ marginTop: '12px', padding: '32px 20px' }}>
              <p style={{ fontWeight: '600' }}>아직 적은 지출이 없어요</p>
              <p className="sub" style={{ fontSize: '15px' }}>
                무엇에 얼마를 썼는지만 적으면 돼요.
              </p>
            </div>
          )}
          <div role="status">
            {removed && (
              <div className="und">
                <span style={{ minWidth: '0', overflowWrap: 'anywhere' }}>
                  {removed.name} {removed.amount.toLocaleString('ko-KR')}원을 지웠어요
                </span>
                <button type="button" className="txt" style={{ flex: 'none', fontSize: '15px' }} onClick={() => undo(removed)}>
                  되돌리기
                </button>
              </div>
            )}
          </div>
          {items.length > 0 && (
            <div className="stb">
              {cost && <Transfers settlement={cost.settlement} loading={loading} />}
              <Link to={`/trips/${tripId}/settlement`} className="txt" style={{ fontSize: '15px' }}>
                정산 상세 보기
              </Link>
            </div>
          )}
        </>
      )}
    </section>
  );
}

/** 누가 누구에게 얼마를 보내는지. 사람별로는 정산 상세에서 본다 */
function Transfers({ settlement, loading }: { settlement: Cost['settlement']; loading: boolean }) {
  const news = notice(settlement);
  return (
    <div aria-busy={loading} style={loading ? { opacity: '.45' } : undefined}>
      {settlement.transfers.length > 0 && (
        <>
          <h3 className="h3">누가 누구에게</h3>
          <ul className="xl">
            {settlement.transfers.map((t, i) => (
              <li key={i} className="stl">
                <span>
                  {t.from}
                  <svg {...ICON} width="18" height="18" aria-hidden={undefined} role="img" aria-label="받을 사람">
                    <path d="M4 12h15M13 6l6 6-6 6" />
                  </svg>
                  {t.to}
                </span>
                <b>{won(t.amount)}</b>
              </li>
            ))}
          </ul>
        </>
      )}
      {news && (
        <p className="sub" style={{ fontSize: '15px' }}>
          {news}
        </p>
      )}
    </div>
  );
}

function Amount(props: { id: string; value: string; invalid: boolean; onChange: (value: string) => void }) {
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
    <div>
      <label className="lab" htmlFor={props.id}>
        금액
      </label>
      <span className="won">
        <input
          id={props.id}
          className="fld"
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

function Extra(props: {
  id: string;
  form: ExpenseForm;
  members: TripMember[];
  onChange: (form: ExpenseForm) => void;
}) {
  const { id, form, members, onChange } = props;
  return (
    <div className="xop">
      <div>
        <label className="lab" htmlFor={`${id}-payer`}>
          낸 사람 <span className="cap">선택</span>
        </label>
        <select
          id={`${id}-payer`}
          className="sel"
          style={{ width: '100%', height: '50px' }}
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
      <div>
        <label className="lab" htmlFor={`${id}-date`}>
          날짜 <span className="cap">선택</span>
        </label>
        <input
          id={`${id}-date`}
          type="date"
          className="fld"
          min="1900-01-01"
          max="2100-12-31"
          value={form.date}
          onChange={(e) => onChange({ ...form, date: e.target.value })}
        />
      </div>
      <div className="w">
        <label className="lab" htmlFor={`${id}-memo`}>
          메모 <span className="cap">선택</span>
        </label>
        <input
          id={`${id}-memo`}
          className="fld"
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
