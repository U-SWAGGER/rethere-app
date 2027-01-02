import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import { api } from '@/shared/api';
import type { WorkList } from '@/shared/api';
import { filterQuery, readFilter } from './workFilter';
import type { Filter } from './workFilter';

// 마지막으로 본 목록. 작품을 보고 뒤로 오면 바로 그려서, 보던 자리로 돌아갈 수 있게 한다. 새로고침하면 사라진다
let last: { query: string; list: WorkList } | undefined;

/** 작품 목록을 불러온다. 고른 조건과 쪽은 주소에만 둔다. 그래서 새로고침하거나 뒤로 가도 그대로다 */
export function useWorks() {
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

  return {
    filter,
    /** 아직 불러오지 않았으면 undefined */
    list,
    failed,
    pages,
    /** 이름, 종류, 시기 가운데 고른 것이 있는지 */
    picked: Boolean(filter.q.trim() || filter.type || filter.decade),
    change,
    clear: () => change({ q: '', type: '', decade: '' }),
    retry: () => setTries((n) => n + 1),
  };
}
