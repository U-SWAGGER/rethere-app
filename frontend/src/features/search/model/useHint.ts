import { useEffect, useState } from 'react';
import { api } from '@/shared/api';
import type { SearchResult } from '@/shared/api';

/** 적고 있는 말의 추천. 글자를 다 적을 때까지 잠깐 기다린다. 적을 말이 없으면 빈 글자를 준다 */
export function useHint(word: string): SearchResult | undefined {
  const [hint, setHint] = useState<{ word: string; result: SearchResult }>();

  useEffect(() => {
    if (!word) return;
    let old = false;
    const timer = setTimeout(() => {
      api<SearchResult>(`/api/search?q=${encodeURIComponent(word)}`)
        .then((result) => !old && setHint({ word, result }))
        .catch(() => {});
    }, 200);
    return () => {
      old = true;
      clearTimeout(timer);
    };
  }, [word]);

  return word && hint?.word === word ? hint.result : undefined;
}
