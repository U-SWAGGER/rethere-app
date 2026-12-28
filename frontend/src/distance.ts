// 미터를 "850m", "1.2km", "24km"로 바꾼다
export function distanceText(meters: number): string {
  const rounded = Math.round(meters / 10) * 10;
  if (rounded < 1000) return `${Math.max(rounded, 10)}m`;
  const km = meters / 1000;
  return km < 9.95 ? `${km.toFixed(1)}km` : `${Math.round(km)}km`;
}

export type Spot = { latitude: number; longitude: number };

/** 두 곳의 직선거리(미터). 하버사인 공식이고 서버의 가까운 장소와 같은 계산이다 */
export function metersBetween(a: Spot, b: Spot): number {
  const rad = (degree: number) => (degree * Math.PI) / 180;
  const dLat = Math.sin(rad(b.latitude - a.latitude) / 2);
  const dLng = Math.sin(rad(b.longitude - a.longitude) / 2);
  const h = dLat * dLat + Math.cos(rad(a.latitude)) * Math.cos(rad(b.latitude)) * dLng * dLng;
  return 2 * 6_371_000 * Math.asin(Math.sqrt(h));
}

// 내 주변으로 보는 거리 [결정, 2026-12-28]
const NEAR_METERS = 1000;

/** 1km 안에 있는 곳을 가까운 순서로 고른다. 좌표가 없는(위치를 공개하지 않는) 곳은 빠진다 */
export function nearMe<T extends { latitude: number | null; longitude: number | null }>(places: T[], here: Spot) {
  return places
    .flatMap((p) =>
      p.latitude === null || p.longitude === null
        ? []
        : [{ ...p, meters: metersBetween(here, { latitude: p.latitude, longitude: p.longitude }) }],
    )
    .filter((p) => p.meters <= NEAR_METERS)
    .sort((a, b) => a.meters - b.meters);
}
