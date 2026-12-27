import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../api';
import type { WorkList } from '../api';
import WorkCard from '../components/WorkCard';
import { DECADES, filterQuery, pageNumbers, readFilter, SORTS, TYPES } from '../workFilter';
import type { Filter } from '../workFilter';

// 마지막으로 본 목록. 작품을 보고 뒤로 오면 바로 그려서, 보던 자리로 돌아갈 수 있게 한다. 새로고침하면 사라진다
let last: { query: string; list: WorkList } | undefined;

// 작품 목록. 고른 조건과 쪽은 주소에만 둔다. 그래서 새로고침하거나 뒤로 가도 그대로다
export default function Works() {
  const [params, setParams] = useSearchParams();
  const filter = readFilter(params);
  const query = filterQuery(filter);
  const [list, setList] = useState(() => (last?.query === query ? last.list : undefined));
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);

  useEffect(() => {
    let old = false;
    setFailed(false);
    api<WorkList>(`/api/works?${query}`)
      // 조건을 빨리 바꾸면 앞의 답이 늦게 올 수 있다
      .then((found) => {
        if (old) return;
        last = { query, list: found };
        setList(found);
      })
      .catch(() => !old && setFailed(true));
    return () => {
      old = true;
    };
  }, [query, tries]);

  // 조건을 바꾸면 첫 쪽부터 본다. 화면을 맨 위로 올리지 않는다
  const change = (part: Partial<Filter>, replace = false) =>
    setParams(filterQuery({ ...filter, page: 1, ...part }), { replace, preventScrollReset: true });

  // 작품이 줄어 없어진 쪽을 열었으면 마지막 쪽으로 옮긴다
  const pages = list?.pages ?? 0;
  useEffect(() => {
    if (list && list.items.length === 0 && pages > 0) change({ page: pages }, true);
  }, [list]);

  const picked = filter.q.trim() || filter.type || filter.decade;

  return (
    <div className="wk wrap">
      <title>작품 | Re:There</title>
      <p className="pl-kick">SCENE → PLACE</p>
      <h1>작품</h1>
      <p className="pl-lead">기억에 남은 장면에서 실제 그 장소까지</p>
      <div className="wk-tools">
        <NameInput value={filter.q} onChange={(q) => change({ q }, true)} />
        <div className="wk-tabs" role="group" aria-label="종류로 거르기">
          {['', ...TYPES].map((type) => (
            <button key={type} onClick={() => change({ type })} aria-pressed={filter.type === type}>
              {type || '전체'}
            </button>
          ))}
        </div>
        <label>
          시기
          <select value={filter.decade} onChange={(e) => change({ decade: e.target.value })}>
            <option value="">전체</option>
            {DECADES.map((d) => (
              <option key={d.value} value={d.value}>
                {d.label}
              </option>
            ))}
          </select>
        </label>
        <label>
          정렬
          <select value={filter.sort} onChange={(e) => change({ sort: e.target.value })}>
            {SORTS.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </select>
        </label>
      </div>
      {failed ? (
        <div className="empty" role="alert">
          <p className="h3">작품을 불러오지 못했어요</p>
          <p className="sub">잠시 뒤에 다시 시도해 주세요.</p>
          <button className="btn sec2" onClick={() => setTries(tries + 1)}>
            다시 불러오기
          </button>
        </div>
      ) : (
        <>
          <p className="wk-n" role="status">
            {list ? `작품 ${list.total}편` : '불러오고 있어요.'}
          </p>
          {list?.total === 0 &&
            (picked ? (
              <div className="empty">
                <p className="h3">조건에 맞는 작품이 없어요</p>
                <p className="sub">이름을 짧게 적거나 조건을 줄여 보세요.</p>
                <button className="btn sec2" onClick={() => change({ q: '', type: '', decade: '' })}>
                  조건 지우기
                </button>
              </div>
            ) : (
              <div className="empty">
                <p className="h3">아직 보여줄 작품이 없어요</p>
                <p className="sub">작품과 촬영지를 준비하고 있어요.</p>
              </div>
            ))}
          {list && (
            <div className="g5">
              {list.items.map((w) => (
                <WorkCard key={w.id} work={w} />
              ))}
            </div>
          )}
          {pages > 1 && <Pager filter={filter} pages={pages} />}
        </>
      )}
    </div>
  );
}

// 글자를 다 적을 때까지 잠깐 기다렸다가 찾는다
function NameInput({ value, onChange }: { value: string; onChange: (q: string) => void }) {
  const [text, setText] = useState(value);
  const sent = useRef(value);

  // 뒤로 가거나 조건을 지우면 칸도 따라 바뀐다. 내가 적어서 바뀐 것이면 그대로 둔다
  useEffect(() => {
    if (value === sent.current) return;
    sent.current = value;
    setText(value);
  }, [value]);

  const latest = useRef(onChange);
  latest.current = onChange;
  useEffect(() => {
    if (text === sent.current) return;
    const timer = setTimeout(() => {
      // 빈칸만 적으면 주소에는 남지 않는다
      sent.current = text.trim() ? text : '';
      latest.current(text);
    }, 300);
    return () => clearTimeout(timer);
  }, [text]);

  return (
    <input
      type="text"
      aria-label="작품 이름으로 거르기"
      placeholder="작품 이름"
      maxLength={50}
      value={text}
      onChange={(e) => setText(e.target.value)}
    />
  );
}

function Pager({ filter, pages }: { filter: Filter; pages: number }) {
  const to = (page: number) => `?${filterQuery({ ...filter, page })}`;
  const { page } = filter;
  return (
    <nav className="pager" aria-label="쪽 이동">
      {page > 1 && (
        <Link to={to(page - 1)} aria-label="앞쪽">
          ‹
        </Link>
      )}
      {pageNumbers(page, pages).map((n, i) =>
        n === null ? (
          <span key={`gap${i}`} aria-hidden="true">
            …
          </span>
        ) : (
          <Link key={n} to={to(n)} aria-label={`${n}쪽`} aria-current={n === page ? 'page' : undefined}>
            {n}
          </Link>
        ),
      )}
      {page < pages && (
        <Link to={to(page + 1)} aria-label="뒤쪽">
          ›
        </Link>
      )}
    </nav>
  );
}
