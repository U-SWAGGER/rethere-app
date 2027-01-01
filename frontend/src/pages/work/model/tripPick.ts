import type { Trip, WorkPlace } from '@/shared/api';

type Place = Pick<WorkPlace, 'visitState' | 'access' | 'locationOpen'>;

/** 여행에 담을 수 없으면 까닭을 준다. 서버도 다시 확인한다 */
export function blockedReason({ visitState, access, locationOpen }: Place): string | undefined {
  if (visitState === 'GONE') return '없어진 촬영지예요';
  if (access === '불가') return '방문할 수 없는 곳이에요';
  if (!locationOpen) return '위치를 공개하지 않는 곳이에요';
}

/** 담기 전에 한 번 물어볼 곳. 사유지와 통제다 */
export const needsAsk = (p: Place) => !blockedReason(p) && p.visitState === 'BLOCKED';

type Made = { title: string; start: string; end: string };

/** 만들라는 요청의 답을 받지 못했을 때, 그사이 만들어진 여행을 찾는다. 있으면 또 만들지 않고 이것을 쓴다 */
export const findMade = (trips: Trip[], { title, start, end }: Made) =>
  trips.find((t) => t.owner && t.placeCount === 0 && t.title === title.trim() && t.startDate === start && t.endDate === (end || start));
