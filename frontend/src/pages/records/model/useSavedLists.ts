import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router';
import { pickList } from '@/entities/list';
import type { Lists } from '@/entities/list';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';

// 저장한 곳과 목록. 고른 목록은 주소에만 둔다
export function useSavedLists() {
  const { openLogin } = useAuth();
  const [params, setParams] = useSearchParams();
  const [data, setData] = useState<Lists>();
  const [failed, setFailed] = useState(false);
  const [note, setNote] = useState<{ text: string; error?: boolean }>();
  const queue = useRef(Promise.resolve());

  const reload = () => api<Lists>('/api/lists').then(setData);
  const load = () => {
    setFailed(false);
    reload().catch(() => setFailed(true));
  };
  useEffect(load, []);

  const show = (id?: number) => {
    setNote(undefined);
    setParams(id ? { list: String(id) } : {}, { replace: true, preventScrollReset: true });
  };

  // 여러 곳을 빨리 눌러도 하나씩 차례로 보낸다
  const remove = (path: string, done: string) => {
    queue.current = queue.current.then(async () => {
      setNote(undefined);
      try {
        await api(path, 'DELETE');
        setNote({ text: done });
      } catch (e) {
        const status = e instanceof ApiError ? e.status : 0;
        if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
        // 다른 창에서 이미 지운 목록이다
        else if (status === 404) setNote({ text: done });
        else setNote({ text: '바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
      }
      await reload().catch(() => {});
    });
  };

  const removePlace = (placeId: number) => {
    const [all, ...named] = data!.lists;
    const listed = named.some((l) => l.placeIds.includes(placeId));
    remove(`/api/lists/${all.id}/places/${placeId}`, `저장한 곳${listed ? '과 목록' : ''}에서 뺐어요.`);
  };
  const removeList = (id: number) => remove(`/api/lists/${id}`, '목록을 지웠어요. 저장한 곳은 그대로예요.');

  return {
    // 첫 번째는 늘 기본 목록 "저장한 곳"이다
    view: data && { all: data.lists[0], named: data.lists.slice(1), ...pickList(data, Number(params.get('list'))) },
    failed,
    load,
    reload,
    show,
    note,
    removePlace,
    removeList,
  };
}
