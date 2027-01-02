import { useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { useAuth } from '@/entities/user';
import { newTripError } from '@/features/add-to-trip';
import { api, ApiError } from '@/shared/api';
import type { Trip } from '@/shared/api';
import { countDays } from '@/shared/lib';
import { firstForm, wrongField } from './tripForm';
import type { Field, Form } from './tripForm';

/** 여행 만들기와 수정. trip이 있으면 수정이다 */
export function useTripForm(trip?: Trip) {
  const { openLogin } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState<Form>(() => firstForm(trip));
  const [error, setError] = useState<{ field?: Field; text: string }>();
  const [busy, setBusy] = useState(false);
  // 그리기 전에 한 번 더 눌러도 같은 여행을 두 개 만들지 않는다
  const sending = useRef(false);

  const send = async (request: () => Promise<string>, failed: string) => {
    if (sending.current) return;
    sending.current = true;
    setBusy(true);
    setError(undefined);
    try {
      // 뒤로 가도 이 화면이 다시 나와 같은 여행을 또 만들지 않게 한다
      navigate(await request(), { replace: true });
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 400) setError({ text: '쓸 수 없는 이름이나 날짜예요. 다시 확인해 주세요.' });
      else if (status === 404) setError({ text: '그사이 지워졌거나 볼 수 없는 여행이에요.' });
      else setError({ text: failed });
    }
    sending.current = false;
    setBusy(false);
  };

  return {
    form,
    error,
    busy,
    change: (part: Partial<Form>) => {
      setForm((old) => ({ ...old, ...part }));
      setError(undefined);
    },
    save: () => {
      const { title, start, end } = form;
      const text = newTripError({ ...form, day: '' }, end ? countDays(start, end) : 1);
      if (text) return setError({ field: wrongField(form), text });
      const body = { title, startDate: start, endDate: end || null };
      return send(
        async () => {
          const saved = await (trip
            ? api<Trip>(`/api/trips/${trip.id}`, 'PATCH', body)
            : api<Trip>('/api/trips', 'POST', body));
          return `/trips/${saved.id}`;
        },
        trip ? '저장하지 못했어요. 잠시 뒤에 다시 눌러 주세요.' : '만들지 못했어요. 잠시 뒤에 다시 눌러 주세요.',
      );
    },
    remove: () =>
      send(async () => {
        await api(`/api/trips/${trip!.id}`, 'DELETE');
        return '/records/trips';
      }, '지우지 못했어요. 잠시 뒤에 다시 눌러 주세요.'),
  };
}
