import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import type { Lists } from '@/entities/list';
import { rememberPage, takeSavePlace, useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';

export type Saved = {
  /** 로그인했는지 아직 모르면 거짓이다. 그동안 누르면 로그인한 사람에게도 로그인 창이 뜨므로 단추를 막는다 */
  ready: boolean;
  has: (placeId: number) => boolean;
  /** 마지막에 누른 장소와 그 결과 */
  note: { placeId: number; text: string; error?: boolean } | undefined;
  save: (placeId: number, on: boolean) => void;
};

// 화면에 있는 저장 단추들이 함께 쓴다. 로그인하지 않고 눌렀으면 로그인하고 돌아왔을 때 저장한다
export function useSaved(): Saved {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  const [ids, setIds] = useState<Set<number>>();
  const [note, setNote] = useState<Saved['note']>();
  // 여러 곳을 빨리 눌러도 하나씩 차례로 보낸다
  const queue = useRef(Promise.resolve());

  const send = async (placeId: number, on: boolean) => {
    setNote(undefined);
    try {
      // 기본 목록의 번호가 필요하다. 다른 창에서 바꾼 것도 이때 맞춘다
      const [saved, ...others] = (await api<Lists>('/api/lists')).lists;
      await api(`/api/lists/${saved.id}/places/${placeId}`, on ? 'PUT' : 'DELETE');
      const next = new Set(saved.placeIds);
      if (on) next.add(placeId);
      else next.delete(placeId);
      setIds(next);
      const listed = others.some((l) => l.placeIds.includes(placeId));
      setNote({ placeId, text: on ? '저장한 곳에 담았어요.' : `저장한 곳${listed ? '과 목록' : ''}에서 뺐어요.` });
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.', on ? placeId : undefined);
      else if (status === 404) setNote({ placeId, text: '지금은 저장할 수 없는 장소예요.', error: true });
      else setNote({ placeId, text: `${on ? '저장하지' : '빼지'} 못했어요. 잠시 뒤에 다시 눌러 주세요.`, error: true });
    }
  };

  useEffect(() => {
    if (!me?.joined) {
      setIds(undefined);
      setNote(undefined);
      return;
    }
    const placeId = takeSavePlace();
    if (placeId) queue.current = queue.current.then(() => send(placeId, true));
    // 못 읽어도 화면은 그대로 쓴다. 누를 때 다시 읽는다
    api<Lists>('/api/lists').then(
      ({ lists }) => setIds((old) => old ?? new Set(lists[0].placeIds)),
      () => {},
    );
  }, [me?.id, me?.joined]);

  return {
    ready: me !== undefined,
    has: (placeId) => ids?.has(placeId) ?? false,
    note,
    save: (placeId, on) => {
      if (me?.joined) queue.current = queue.current.then(() => send(placeId, on));
      else if (me) {
        rememberPage(placeId);
        navigate('/join');
      } else openLogin(undefined, placeId, '장소를 저장하려면');
    },
  };
}
