import type { MapPin, MyReview } from '@/shared/api';

type Pin = Pick<MapPin, 'placeId' | 'name' | 'latitude' | 'longitude' | 'visitState' | 'access'>;

/** 핀은 장소마다 하나다. 위치를 공개하지 않거나 숨긴 곳은 찍지 않는다 */
export function pinsOf(list: Pick<MyReview, 'place'>[]): Pin[] {
  const pins = new Map<number, Pin>();
  for (const { place: p } of list)
    if (p && p.latitude !== null && p.longitude !== null)
      pins.set(p.placeId, { ...p, latitude: p.latitude, longitude: p.longitude });
  return [...pins.values()];
}
