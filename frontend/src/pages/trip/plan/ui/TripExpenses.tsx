import { useCallback, useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router';
import { notice, won } from '@/entities/settlement';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Expense, TripMember } from '@/shared/api';
import { monthDay } from '@/shared/lib';
import { Button, Icon } from '@/shared/ui';
import { amountOf, changes, EMPTY, problem, toBody, toForm } from '../model/expense';
import type { ExpenseForm } from '../model/expense';
import { Amount, Extra } from './ExpenseFields';
import parts from './Parts.module.css';
import type { Cost } from './TripCosts';
import styles from './TripExpenses.module.css';

/** 항목 아래의 작은 글. 적은 것만 나온다 */
const detail = (e: Expense) =>
  [e.payerName && `${e.payerName} 결제`, e.spentOn && monthDay(e.spentOn), e.memo].filter(Boolean).join(', ');

// 여행 화면의 "여행 정산". 일행이면 누가 적었든 더하고 고치고 지운다.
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
      <p role="alert" className={parts.error}>
        {error.text}
      </p>
    );

  return (
    <section className={parts.panel} aria-labelledby="expense-title">
      <h2 id="expense-title" ref={title} tabIndex={-1}>
        여행 정산
      </h2>
      {alert('list')}
      {items && (
        <>
          <div aria-live="polite">
            <p className={styles.total}>{won(items.reduce((sum, x) => sum + x.amount, 0))}</p>
            <p className={parts.hint}>총 지출, {items.length}건</p>
          </div>
          <form className={styles.add} onSubmit={add} noValidate>
            <div className={styles.line}>
              <div className={parts.field}>
                <label htmlFor="xn">지출 항목</label>
                <input
                  id="xn"
                  ref={first}
                  className={parts.input}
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
              <Button type="submit">추가</Button>
            </div>
            {alert('add')}
            <button type="button" className={parts.text} aria-expanded={more} onClick={() => setMore(!more)}>
              낸 사람, 날짜, 메모도 적기
              <Icon name="chevron-down" size={18} />
            </button>
            {more && <Extra id="xo" form={form} members={members} onChange={setForm} />}
          </form>
          {items.length > 0 ? (
            <ul className={parts.rows}>
              {items.map((x) => (
                <li key={x.id}>
                  {editing?.before.id === x.id ? (
                    <form className={styles.edit} onSubmit={edit} noValidate>
                      <div className={styles.two}>
                        <div className={parts.field}>
                          <label htmlFor="xen">지출 항목</label>
                          <input
                            id="xen"
                            className={parts.input}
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
                      <div className={styles.done}>
                        <Button type="submit">저장</Button>
                        <button className={parts.text} type="button" onClick={close}>
                          취소
                        </button>
                      </div>
                    </form>
                  ) : (
                    <>
                      <div className={parts.grow}>
                        <strong>{x.name}</strong>
                        {detail(x) && <small>{detail(x)}</small>}
                      </div>
                      <b className={styles.amount}>{won(x.amount)}</b>
                      <span className={styles.tools}>
                        <button
                          type="button"
                          id={`expense-edit-${x.id}`}
                          className={parts.icon}
                          aria-label={`${x.name} 수정`}
                          onClick={() => {
                            setEditing({ before: x, form: toForm(x) });
                            setRemoved(undefined);
                            setError(undefined);
                          }}
                        >
                          <Icon name="pencil" size={18} />
                        </button>
                        <button type="button" className={parts.icon} aria-label={`${x.name} 지우기`} onClick={() => remove(x)}>
                          <Icon name="trash" size={18} />
                        </button>
                      </span>
                    </>
                  )}
                </li>
              ))}
            </ul>
          ) : (
            <div className={styles.empty}>
              <strong>아직 적은 지출이 없어요</strong>
              <p>무엇에 얼마를 썼는지만 적으면 돼요.</p>
            </div>
          )}
          <div role="status">
            {removed && (
              <div className={styles.removed}>
                <span className={parts.grow}>
                  {removed.name} {won(removed.amount)}을 지웠어요
                </span>
                <button type="button" className={parts.text} onClick={() => undo(removed)}>
                  되돌리기
                </button>
              </div>
            )}
          </div>
          {items.length > 0 && (
            <div className={styles.settle}>
              {cost && <Transfers settlement={cost.settlement} loading={loading} />}
              <Link to={`/trips/${tripId}/settlement`} className={parts.text}>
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
    <div aria-busy={loading} className={styles.transfers}>
      {settlement.transfers.length > 0 && (
        <>
          <h3>누가 누구에게</h3>
          <ul className={parts.rows}>
            {settlement.transfers.map((t, i) => (
              <li key={i}>
                <span className={parts.grow}>
                  {t.from} <span className={parts.live}>님이 보낼 사람은</span>
                  <Icon name="arrow-right" size={16} /> {t.to}
                </span>
                <b className={styles.amount}>{won(t.amount)}</b>
              </li>
            ))}
          </ul>
        </>
      )}
      {news && <p className={parts.sub}>{news}</p>}
    </div>
  );
}
