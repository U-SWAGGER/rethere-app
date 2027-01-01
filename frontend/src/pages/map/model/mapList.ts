import type { MapPin, PlaceItem, PlaceList } from '@/shared/api';

/** 내 주변을 볼 때만 meters가 있다 */
export type Row = PlaceItem & { meters?: number };

export const hasPin = <T extends PlaceItem>(p: T): p is T & MapPin => p.latitude !== null && p.longitude !== null;

/** 상태마다의 수. 내 주변으로 거르면 서버가 센 수와 달라서 빈 글자를 준다 */
export function countOf(list: PlaceList | undefined, near: boolean, state: string): string {
  if (!list || near) return '';
  const { OPEN, WAITING, CLOSED } = list.counts;
  return ` ${state ? list.counts[state as keyof PlaceList['counts']] : OPEN + WAITING + CLOSED}`;
}

/** 고를 수 있는 지역. 주소에 적힌 지역이 목록에 없어도 고른 것으로 보이게 더한다 */
export function regionOptions(regions: string[], picked: string) {
  const all = new Set([...regions, ...(picked ? [picked] : [])]);
  return [{ value: '', label: '전국' }, ...[...all].map((r) => ({ value: r, label: r }))];
}
