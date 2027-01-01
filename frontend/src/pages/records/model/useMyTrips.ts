import { useEffect, useState } from 'react';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { Trip } from '@/shared/api';

// 내 여행과 지운 여행
export function useMyTrips() {
  const { openLogin } = useAuth();
  const [data, setData] = useState<{ trips: Trip[]; deleted: Trip[] }>();
  const [failed, setFailed] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const read = async () => {
    const [trips, deleted] = await Promise.all([api<Trip[]>('/api/trips'), api<Trip[]>('/api/trips/deleted')]);
    setData({ trips, deleted });
  };
  const load = () => {
    setFailed(false);
    read().catch(() => setFailed(true));
  };
  useEffect(load, []);

  const restore = async (id: number) => {
    setBusy(true);
    setError('');
    try {
      await api(`/api/trips/${id}/restore`, 'POST');
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      else if (status === 404) setError('되살릴 수 없는 여행이에요. 30일이 지났거나 이미 되살렸어요.');
      else setError('되살리지 못했어요. 잠시 뒤에 다시 눌러 주세요.');
    }
    await read().catch(() => {});
    setBusy(false);
  };

  return { data, failed, load, error, busy, restore };
}
