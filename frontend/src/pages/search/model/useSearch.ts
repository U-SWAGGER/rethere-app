import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import { api } from '@/shared/api';
import type { SearchResult } from '@/shared/api';
import { FIRST_WORKS, MORE_WORKS, readTab } from './searchView';
import type { Tab } from './searchView';

/** 찾기. 찾은 말(q)과 고른 칸(t)은 주소에만 둔다. 그래서 새로고침하거나 뒤로 가도 그대로다 */
export function useSearch() {
  const [params, setParams] = useSearchParams();
  const q = (params.get('q') ?? '').trim();
  const [found, setFound] = useState<{ q: string; result: SearchResult }>();
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);
  const [shownWorks, setShownWorks] = useState(FIRST_WORKS);

  useEffect(() => {
    if (!q) return;
    let old = false;
    setFailed(false);
    setShownWorks(FIRST_WORKS);
    api<SearchResult>(`/api/search?q=${encodeURIComponent(q)}`)
      // 빨리 다시 찾으면 앞의 답이 늦게 올 수 있다
      .then((result) => !old && setFound({ q, result }))
      .catch(() => !old && setFailed(true));
    return () => {
      old = true;
    };
  }, [q, tries]);

  return {
    q,
    tab: readTab(params.get('t')),
    result: found?.q === q ? found.result : undefined,
    failed,
    shownWorks,
    go: (word: string) => setParams({ q: word }),
    pick: (t: Tab) => setParams(t ? { q, t } : { q }, { replace: true, preventScrollReset: true }),
    more: () => setShownWorks((n) => n + MORE_WORKS),
    retry: () => setTries((n) => n + 1),
  };
}
