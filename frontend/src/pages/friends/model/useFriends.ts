import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Friends } from '@/shared/api';
import { cleanCode, codeError } from './friendCode';

export type Friend = Friends['list'][number];

const GONE = { 404: '그사이 바뀌었어요. 목록을 다시 확인해 주세요.' };

/** 친구 목록과 요청. memberId를 알 때만 불러온다 */
export function useFriends(memberId: number | undefined) {
  const { openLogin } = useAuth();
  const [data, setData] = useState<Friends>();
  const [failed, setFailed] = useState(false);
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();

  const load = useCallback(() => api<Friends>('/api/friends').then(setData), []);
  const open = useCallback(() => {
    setFailed(false);
    load().catch(() => setFailed(true));
  }, [load]);

  useEffect(() => {
    if (memberId !== undefined) open();
  }, [memberId, open]);

  // 끝나면 성공이든 실패든 목록을 다시 읽는다. 그사이 상대가 취소했거나 먼저 요청했을 수 있다
  const run = async (path: string, method: string, done: string, body?: unknown, errors: Record<number, string> = GONE) => {
    setBusy(true);
    try {
      await api(path, method, body);
      setMessage({ text: done });
      return true;
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setMessage({ text: errors[status] ?? '하지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
      return false;
    } finally {
      await load().catch(() => {});
      setBusy(false);
    }
  };

  const add = async () => {
    const wrong = codeError(code, data?.code);
    if (wrong) return setMessage({ text: wrong, error: true });
    const sent = await run('/api/friends', 'POST', '친구 요청을 보냈어요.', { code }, {
      404: '없는 코드예요. 다시 확인해 주세요.',
      409: '이미 친구이거나 요청이 있어요. 목록을 확인해 주세요.',
    });
    if (sent) setCode('');
  };

  const copy = () =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(data!.code))
      .then(
        () => setMessage({ text: '친구 코드를 복사했어요.' }),
        () => setMessage({ text: '복사하지 못했어요. 코드를 직접 적어 주세요.', error: true }),
      );

  return {
    /** 아직 불러오지 못했으면 undefined */
    data,
    failed,
    retry: open,
    code,
    type: (text: string) => {
      setCode(cleanCode(text));
      setMessage(undefined);
    },
    busy,
    message,
    add,
    copy,
    accept: (f: Friend) => run(`/api/friends/${f.id}/accept`, 'POST', `${f.nickname} 님과 친구가 됐어요.`),
    remove: (f: Friend) => run(`/api/friends/${f.id}`, 'DELETE', `${f.nickname} 님을 목록에서 지웠어요.`),
  };
}
