import type { SavedPlace } from '@/entities/list';
import type { TripPlace } from '@/shared/api';

/** 담을 수 없는 까닭. 담아 볼 수 있으면 undefined다. 마지막에는 서버가 다시 확인한다 (docs/11 "일정에 담기") */
export function cannotAdd(p: Pick<SavedPlace, 'name' | 'visitState' | 'access'>): string | undefined {
  if (p.name === null) return '지금은 볼 수 없어서 담을 수 없어요';
  if (p.visitState === 'GONE') return '없어진 곳이라 담을 수 없어요';
  if (p.access === '불가') return '방문할 수 없는 곳이라 담을 수 없어요';
}

/** 이미 일정의 어디에 있는지. 없으면 undefined다. 같은 곳을 다른 날에 또 담을 수 있어서 알리기만 한다 */
export function alreadyIn(places: Pick<TripPlace, 'placeId' | 'day'>[], placeId: number): string | undefined {
  const days = [...new Set(places.filter((p) => p.placeId === placeId).map((p) => p.day))];
  if (!days.length) return undefined;
  const dated = days.filter((d) => d !== null).sort((a, b) => a - b);
  return `일정에 있어요: ${[...dated.map((d) => `${d}일`), ...(days.includes(null) ? ['날짜 안 정함'] : [])].join(', ')}`;
}
