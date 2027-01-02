import type { TripPlace } from '@/shared/api';
import type { Spot } from '@/shared/lib';

/** 지도와 이동선에 넣는 것. 촬영지가 아닌 것, 볼 수 없는 장소, 위치를 공개하지 않는 곳은 좌표가 없다. 없어진 곳은 뺀다 */
export const hasSpot = <T extends Pick<TripPlace, 'name' | 'latitude' | 'longitude' | 'visitState'>>(
  p: T,
): p is T & Spot & { name: string } =>
  p.latitude !== null && p.longitude !== null && p.visitState !== 'GONE';

/** 다른 사람에게 보내는 글에 넣을 곳. 볼 수 없는 장소, 없어진 곳, 촬영지가 아닌 것(숙소, 식사, 기타)은 뺀다 */
export const canShare = (p: TripPlace) => p.kind === 'PLACE' && !p.hidden && p.visitState !== 'GONE';

/** 그날 갈 곳의 이름. 다른 사람에게 보내는 글과 그림에 넣는다 */
export const namesToShare = (places: TripPlace[], day: number) =>
  places.filter((p) => p.day === day && canShare(p)).map((p) => p.name!);
