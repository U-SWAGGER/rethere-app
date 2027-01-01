import { api, ApiError } from '@/shared/api';
import type { TripPlace, Warning } from '@/shared/api';

/** day가 null이면 "날짜를 안 정한 곳"에 넣는다. confirmed는 경고를 보고도 넣겠다고 했을 때만 참이다 */
type Add = { placeId: number; day: number | null; memo?: string | null; confirmed?: boolean };

/**
 * 촬영지 한 곳을 여행에 담는다. 쉬는 날이나 사유지, 통제면 담지 않고 경고를 돌려준다. 물어보고 confirmed로 다시 부른다.
 * 그 밖에는 ApiError를 던진다. 고른 날이 여행 밖이면 400, 볼 수 없는 여행이면 404, 담을 수 없는 장소면 409다.
 *
 * 같은 곳을 두 번 담는 것을 서버가 막지 않는다. 답을 받지 못했으면 다시 부르기 전에 일정을 새로 불러와 확인한다.
 */
export async function addTripPlace(tripId: number, add: Add): Promise<{ added: TripPlace } | { warnings: Warning[] }> {
  try {
    return { added: await api<TripPlace>(`/api/trips/${tripId}/places`, 'POST', add) };
  } catch (e) {
    if (e instanceof ApiError && e.status === 422) return { warnings: e.warnings };
    throw e;
  }
}
