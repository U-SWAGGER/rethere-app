import { useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';

/** 이름 고치기. name은 고치는 중일 때만 값이 있다 */
export function useName() {
  const { me, reload, openLogin } = useAuth();
  const [name, setName] = useState<string>();
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<{ text: string; error?: boolean }>();

  const change = (next?: string) => {
    setName(next);
    setMessage(undefined);
  };

  /** 바꿨으면 참이다 */
  const save = async () => {
    if (!name?.trim()) {
      setMessage({ text: '이름을 적어 주세요.', error: true });
      return false;
    }
    setSaving(true);
    try {
      await api('/api/me', 'PATCH', { nickname: name });
      await reload();
      setName(undefined);
      setMessage({ text: '이름을 바꿨어요.' });
      return true;
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setMessage({ text: '쓸 수 없는 이름이에요. 다른 이름을 적어 주세요.', error: true });
      else setMessage({ text: '바꾸지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
      return false;
    } finally {
      setSaving(false);
    }
  };

  return { name, saving, message, start: () => change(me?.nickname ?? ''), type: change, cancel: () => change(), save };
}
