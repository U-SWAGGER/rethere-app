import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { addTripPlace } from '@/entities/trip';
import { useAuth } from '@/entities/user';
import { newTripError } from '@/features/add-to-trip';
import { api, ApiError } from '@/shared/api';
import type { Trip, TripDetail, WorkPlace } from '@/shared/api';
import { countDays } from '@/shared/lib';
import { findMade, needsAsk } from './tripPick';

const EMPTY = { title: '', start: '', end: '' };

/** 작품의 촬영지를 골라 새 여행을 만든다. 모두 담으면 그 여행으로 옮겨 간다. close는 창을 닫는 함수다 */
export function useMakeTrip(places: WorkPlace[], close: () => void) {
  const navigate = useNavigate();
  const { openLogin } = useAuth();
  const [form, setForm] = useState(EMPTY);
  const [picked, setPicked] = useState<ReadonlySet<number>>(new Set());
  // 사유지나 통제인 것을 보고도 담겠다고 한 곳
  const [agreed, setAgreed] = useState<ReadonlySet<number>>(new Set());
  const [asking, setAsking] = useState<WorkPlace>();
  const [trip, setTrip] = useState<Trip>();
  // 여행은 만들었지만 담지 못한 곳
  const [left, setLeft] = useState<WorkPlace[]>([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  // 빨리 두 번 눌러도 한 번만 만든다
  const sending = useRef(false);
  // 만들라고 보냈는데 답을 받지 못했다. 만들어졌을 수도 있다
  const unsure = useRef(false);
  // 보내는 동안 창을 닫았으면 다른 화면으로 옮기지 않는다
  const shown = useRef(true);
  useEffect(() => {
    shown.current = true;
    return () => {
      shown.current = false;
    };
  }, []);

  const make = async () => {
    const made = unsure.current ? findMade(await api<Trip[]>('/api/trips'), form) : undefined;
    if (made) return made;
    try {
      return await api<Trip>('/api/trips', 'POST', { title: form.title, startDate: form.start, endDate: form.end || null });
    } catch (e) {
      unsure.current = !(e instanceof ApiError) || e.status >= 500;
      throw e;
    }
  };

  const send = async (chosen: WorkPlace[], confirmed: ReadonlySet<number>) => {
    if (sending.current) return;
    sending.current = true;
    setBusy(true);
    setError('');
    let made = trip;
    try {
      let todo = chosen;
      if (made) {
        // 답만 받지 못하고 담긴 곳이 있을 수 있다. 같은 곳을 두 번 담지 않게 먼저 본다
        const { places: has } = await api<TripDetail>(`/api/trips/${made.id}`);
        todo = chosen.filter((p) => !has.some((h) => h.placeId === p.id));
      } else {
        made = await make();
        setTrip(made);
      }
      const missed: WorkPlace[] = [];
      for (const p of todo) {
        try {
          const answer = await addTripPlace(made.id, { placeId: p.id, day: null, ...(confirmed.has(p.id) && { confirmed: true }) });
          // 그사이 사유지나 통제로 바뀐 곳은 담지 않고 알린다
          if ('warnings' in answer) missed.push(p);
        } catch (e) {
          if (e instanceof ApiError && e.status === 401) throw e;
          missed.push(p);
        }
      }
      setLeft(missed);
      if (!missed.length && shown.current) navigate(`/trips/${made.id}`);
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        close();
        openLogin(`로그인이 풀렸어요. 다시 로그인해 주세요.${made ? ' 만든 여행은 내 여행에 있어요.' : ''}`);
      } else if (made) {
        setLeft(chosen);
        setError('담지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
      } else
        setError(
          status === 400
            ? '쓸 수 없는 이름이나 날짜예요. 다시 확인해 주세요.'
            : '여행을 만들지 못했어요. 잠시 뒤에 다시 눌러 주세요.',
        );
    } finally {
      sending.current = false;
      setBusy(false);
    }
  };

  // 물어볼 곳이 남았으면 하나씩 묻고, 다 물었으면 만든다
  const go = (ids: ReadonlySet<number>, confirmed: ReadonlySet<number>) => {
    const chosen = places.filter((p) => ids.has(p.id));
    if (!chosen.length) return setError('갈 곳을 하나 이상 골라 주세요.');
    const ask = chosen.find((p) => needsAsk(p) && !confirmed.has(p.id));
    if (ask) return setAsking(ask);
    void send(chosen, confirmed);
  };

  return {
    form,
    change: (part: Partial<typeof EMPTY>) => setForm((old) => ({ ...old, ...part })),
    picked,
    toggle: (id: number) =>
      setPicked((old) => {
        const next = new Set(old);
        if (!next.delete(id)) next.add(id);
        return next;
      }),
    submit: () => {
      if (sending.current) return;
      const length = form.start && form.end ? countDays(form.start, form.end) : 1;
      const wrong = newTripError({ ...form, day: '' }, length);
      if (wrong) return setError(wrong);
      setError('');
      go(picked, agreed);
    },
    /** 담지 못한 곳만 같은 여행에 다시 담는다 */
    retry: () => void send(left, agreed),
    asking,
    answer: (yes: boolean) => {
      const id = asking!.id;
      setAsking(undefined);
      if (yes) {
        const next = new Set(agreed).add(id);
        setAgreed(next);
        return go(picked, next);
      }
      const next = new Set([...picked].filter((p) => p !== id));
      setPicked(next);
      go(next, agreed);
    },
    trip,
    left,
    error,
    busy,
  };
}
