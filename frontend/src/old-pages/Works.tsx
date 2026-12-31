import { Link } from 'react-router';
import { DECADES, filterQuery, pageNumbers, SORTS, TYPES, useWorks } from '@/pages/works';
import type { Filter } from '@/pages/works';
import { FilterInput } from '@/shared/ui';
import WorkCard from '../components/WorkCard';

// 옛 작품 목록. 새 화면은 pages/works에 있다. 되돌릴 때를 위해 남겼고 다음 PR에서 지운다
export default function Works() {
  const { filter, list, failed, pages, picked, change, clear, retry } = useWorks();

  return (
    <div className="wk wrap">
      <title>작품 | Re:There</title>
      <p className="pl-kick">SCENE → PLACE</p>
      <h1>작품</h1>
      <p className="pl-lead">기억에 남은 장면에서 실제 그 장소까지</p>
      <div className="wk-tools">
        <FilterInput
          label="작품 이름으로 거르기"
          placeholder="작품 이름"
          value={filter.q}
          onChange={(q) => change({ q }, true)}
        />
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
          <button className="btn sec2" onClick={retry}>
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
                <button className="btn sec2" onClick={clear}>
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
