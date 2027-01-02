import { useEffect, useState } from 'react';
import { sameWork } from '@/entities/place-request';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { OpenRequest } from '@/shared/api';
import { EMPTY, failText, missing, toBody } from './requestForm';
import type { Form } from './requestForm';

const DRAFT = 'requestDraft';

/** 촬영지 찾기 요청 쓰기와, 이미 찾고 있는 장면을 함께 기다리기 */
export function useRequest() {
  const { me, openLogin } = useAuth();
  const [form, setForm] = useState<Form>(() => JSON.parse(sessionStorage.getItem(DRAFT) ?? 'null') ?? EMPTY);
  const [open, setOpen] = useState<OpenRequest[]>([]);
  const [sent, setSent] = useState<string>();
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string>();
  const joined = me?.joined;

  // 찾는 중인 요청을 못 읽어도 요청은 보낼 수 있다
  useEffect(() => {
    if (joined) api<OpenRequest[]>('/api/requests').then(setOpen, () => {});
  }, [joined]);

  // 로그인하고 돌아오면 이어서 쓴다
  const login = (note?: string) => {
    sessionStorage.setItem(DRAFT, JSON.stringify(form));
    openLogin(note, undefined, note ? undefined : '촬영지 찾기를 요청하려면');
  };

  const post = async (url: string, body?: object) => {
    if (!joined) return login();
    setSending(true);
    setError(undefined);
    try {
      await api(url, 'POST', body);
      sessionStorage.removeItem(DRAFT);
      return true;
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) login('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else setError(failText(status));
    } finally {
      setSending(false);
    }
  };

  return {
    form,
    sent,
    sending,
    error,
    same: open.filter((r) => sameWork(r.workTitle, form.workTitle)),
    type: (key: keyof Form, text: string) => {
      setForm({ ...form, [key]: text });
      setError(undefined);
    },
    send: async () => {
      const lack = missing(form);
      if (lack) return setError(lack);
      if (await post('/api/requests', toBody(form))) setSent(form.workTitle.trim());
    },
    wait: async (r: OpenRequest) => {
      if (await post(`/api/requests/${r.id}/wait`))
        setOpen((list) => list.map((o) => (o.id === r.id ? { ...o, mine: true, waiting: o.waiting + 1 } : o)));
    },
    again: () => {
      setForm(EMPTY);
      setSent(undefined);
    },
  };
}
