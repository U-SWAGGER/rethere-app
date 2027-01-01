import type { VisitState, WorkPlace } from '@/shared/api';

/** 고른 상태. 빈 글자는 전체다 */
export type Picked = '' | 'open' | 'waiting' | 'closed';

// 상태별 수와 거르기에서 묶는 단위. 없어진 곳은 갈 수 없는 곳에 넣는다
const GROUPS: { value: Picked; label: string; states: VisitState[] }[] = [
  { value: 'open', label: '지금 갈 수 있는 곳', states: ['OPEN'] },
  { value: 'waiting', label: '확인 중', states: ['WAITING'] },
  { value: 'closed', label: '갈 수 없는 곳', states: ['BLOCKED', 'GONE'] },
];

type Stated = Pick<WorkPlace, 'visitState'>;

/** 고른 상태의 장소. 순서는 서버가 준 그대로다 */
export function pickPlaces<T extends Stated>(places: T[], picked: Picked): T[] {
  const group = GROUPS.find((g) => g.value === picked);
  return group ? places.filter((p) => group.states.includes(p.visitState)) : places;
}

/** 거르는 단추. 단추마다 그 상태의 수를 함께 적는다 */
export const stateChips = (places: Stated[]) =>
  [{ value: '' as Picked, label: '전체' }, ...GROUPS].map(({ value, label }) => ({
    value,
    label: `${label} ${pickPlaces(places, value).length}`,
  }));

/** 지도에 찍을 수 있는 곳. 위치를 공개하지 않는 곳은 좌표가 없어서 빠진다 */
export const pinsOf = (places: WorkPlace[]) =>
  places.flatMap(({ id, latitude, longitude, ...p }) =>
    latitude !== null && longitude !== null ? [{ ...p, placeId: id, latitude, longitude }] : [],
  );
