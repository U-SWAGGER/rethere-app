import { useEffect, useRef, useState } from 'react';
import { addTripPlace } from '@/entities/trip';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Trip, Warning } from '@/shared/api';
import { countDays } from '@/shared/lib';
import { dayOfNew, newTripError } from './newTrip';
import type { NewTrip } from './newTrip';

const EMPTY: NewTrip = { title: '', start: '', end: '', day: '' };

const FAILED: Record<number, string> = {
  400: '쓸 수 없는 이름이나 날짜예요. 다시 확인해 주세요.',
  404: '그사이 지워졌거나 볼 수 없는 여행이에요.',
  409: '지금은 담을 수 없는 장소예요.',
};

type Target = { trip: Trip; day: number | null };

/** 장소 하나를 내 여행이나 새 여행에 담는다. close는 창을 닫는 함수다 */
export function useAddToTrip(placeId: number, close: () => void) {
  const { openLogin } = useAuth();
  const [trips, setTrips] = useState<Trip[]>();
  const [memo, setMemo] = useState('');
  const [form, setForm] = useState(EMPTY);
  const [added, setAdded] = useState<Target>();
  const [asking, setAsking] = useState<Target & { warnings: Warning[] }>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  // 같은 곳을 두 번 담는 것을 서버가 막지 않는다. 빨리 두 번 눌러도 한 번만 보낸다
  const sending = useRef(false);

  useEffect(() => {
    api<Trip[]>('/api/trips').then(setTrips, () => setError('여행을 불러오지 못했어요. 잠시 뒤에 다시 열어 주세요.'));
  }, []);

  const run = async (request: () => Promise<void>) => {
    if (sending.current) return;
    sending.current = true;
    setBusy(true);
    setError('');
    setAdded(undefined);
    try {
      await request();
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) {
        close();
        openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      } else setError(FAILED[status] ?? '담지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    } finally {
      sending.current = false;
      setBusy(false);
    }
  };

  const send = async (trip: Trip, day: number | null, confirmed = false) => {
    const answer = await addTripPlace(trip.id, { placeId, day, memo: memo || null, ...(confirmed && { confirmed }) });
    if ('warnings' in answer) return setAsking({ trip, day, warnings: answer.warnings });
    setTrips((list) => list?.map((t) => (t.id === trip.id ? { ...t, placeCount: t.placeCount + 1 } : t)));
    setAdded({ trip, day });
  };

  const { title, start, end } = form;
  const length = start && end ? countDays(start, end) : 1;

  const create = () => {
    if (sending.current) return;
    setAdded(undefined);
    const wrong = newTripError(form, length);
    if (wrong) return setError(wrong);
    const day = dayOfNew(form, length);
    void run(async () => {
      const trip = await api<Trip>('/api/trips', 'POST', { title, startDate: start, endDate: end || null });
      // 담기에 실패해도 만든 여행은 목록에 보여서, 또 만들지 않고 다시 담을 수 있다
      setTrips((list) => [trip, ...(list ?? [])]);
      setForm(EMPTY);
      await send(trip, day);
    });
  };

  return {
    trips,
    memo,
    setMemo,
    form,
    length,
    // 날짜를 바꾸면 고른 날이 다른 날짜가 되거나 없어지므로 다시 고르게 한다
    change: (next: Partial<NewTrip>) => setForm((old) => ({ ...old, ...('start' in next || 'end' in next ? { day: '' } : {}), ...next })),
    added,
    error,
    busy,
    asking,
    stopAsking: () => setAsking(undefined),
    add: (trip: Trip, day: number | null, confirmed?: boolean) => void run(() => send(trip, day, confirmed)),
    create,
  };
}
