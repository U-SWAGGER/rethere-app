import { useCallback, useEffect, useState } from 'react';
import type { RefObject } from 'react';
import type { Lists, SavedPlace } from '@/entities/list';
import { addTripPlace } from '@/entities/trip';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { ClosedDays, PlaceDetail, TripDetail, Warning } from '@/shared/api';
import { countDays } from '@/shared/lib';

type Asking = { place: SavedPlace; day: number | null; warnings: Warning[]; closedDays: ClosedDays | null };
/** placeId가 없으면 어느 한 곳의 일이 아니다 */
type Note = { placeId?: number; text: string; error?: boolean };

/**
 * 저장한 곳을 불러오고 한 곳씩 담는다.
 *
 * @param reload 일정을 새로 불러온다. 볼 수 없게 된 여행이면 부르는 화면이 "찾는 화면이 없어요"로 바뀐다
 * @param busy 보내는 중인지. 창을 닫았다 다시 열어도 이어지게 창 밖에서 준다
 * @param close 창을 닫는다
 */
export function useAddSaved(trip: TripDetail, reload: () => Promise<void>, busy: RefObject<boolean>, close: () => void) {
  const { openLogin } = useAuth();
  const [data, setData] = useState<Lists>();
  const [failed, setFailed] = useState(false);
  const [day, setDay] = useState<number | null>(null);
  const [asking, setAsking] = useState<Asking>();
  const [note, setNote] = useState<Note>();
  const [adding, setAdding] = useState<number>();

  const login = useCallback(() => {
    close();
    openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
  }, [close, openLogin]);

  const load = useCallback(() => {
    setFailed(false);
    return api<Lists>('/api/lists').then(setData, (e) => {
      if (e instanceof ApiError && e.status === 401) login();
      else setFailed(true);
    });
  }, [login]);
  useEffect(() => void load(), []);

  // 창을 연 동안 일행이 여행을 줄이면 고른 날이 없어진다
  const lostDay = () => {
    setDay(null);
    setAsking(undefined);
    setNote({ text: '여행 날짜가 바뀌어 고른 날이 없어졌어요. 담을 날을 다시 골라 주세요.', error: true });
  };
  const days = countDays(trip.startDate, trip.endDate);
  useEffect(() => {
    if (day !== null && day > days) lostDay();
  }, [day, days]);

  const send = async (place: SavedPlace, to: number | null, confirmed: boolean) => {
    const say = (text: string, error = true) => setNote({ placeId: place.placeId, text, error });
    try {
      const result = await addTripPlace(trip.id, { placeId: place.placeId, day: to, ...(confirmed && { confirmed }) });
      if ('warnings' in result) {
        // 저장한 곳에는 휴무일이 없다. 못 읽어도 쉬는 날이라는 것은 알린다
        const closedDays = result.warnings.includes('CLOSED')
          ? await api<PlaceDetail>(`/api/places/${place.placeId}`).then(
              (p) => p.closedDays,
              () => null,
            )
          : null;
        return setAsking({ place, day: to, warnings: result.warnings, closedDays });
      }
      say(to === null ? '날짜를 안 정한 곳에 담았어요.' : `${to}일에 담았어요.`, false);
      await reload().catch(() => say('담았어요. 바뀐 일정은 아직 불러오지 못했어요.', false));
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) return login();
      const fresh = await reload().then(
        () => true,
        () => false,
      );
      if (status === 400) lostDay();
      else if (status === 404) say('볼 수 없는 여행이에요. 일정을 다시 열어 주세요.');
      else if (status === 409) {
        say('지금은 담을 수 없는 장소예요.');
        // 그사이 숨겼거나 없어진 곳이다. 못 읽어도 앞의 목록은 그대로 쓴다
        await api<Lists>('/api/lists').then(setData, () => {});
      }
      // 담겼는데 답만 못 받았을 수 있다. 다시 보내면 두 번 담길 수 있어서 저절로 보내지 않는다
      else if (fresh) say('담겼는지 확인하지 못했어요. 일정에 있는지 보고, 없으면 다시 눌러 주세요.');
      else say('인터넷이 끊겨 담겼는지 알 수 없어요. 연결된 뒤에 일정을 먼저 확인해 주세요.');
    }
  };

  const add = async (place: SavedPlace, to: number | null, confirmed = false) => {
    if (busy.current) return;
    busy.current = true;
    setAdding(place.placeId);
    setNote(undefined);
    await send(place, to, confirmed);
    busy.current = false;
    setAdding(undefined);
  };

  return { data, failed, load, day, setDay, days, asking, setAsking, note, adding, add };
}
