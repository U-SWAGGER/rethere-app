// 미터를 "850m", "1.2km", "24km"로 바꾼다
export function distanceText(meters: number): string {
  const rounded = Math.round(meters / 10) * 10;
  if (rounded < 1000) return `${Math.max(rounded, 10)}m`;
  const km = meters / 1000;
  return km < 9.95 ? `${km.toFixed(1)}km` : `${Math.round(km)}km`;
}
