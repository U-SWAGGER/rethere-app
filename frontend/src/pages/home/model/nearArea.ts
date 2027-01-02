/** 좁은 카드에 적는 주소. "강원특별자치도 강릉시 주문진읍 …"은 "강릉시 주문진읍", "인천광역시 제물포구 …"는 "인천 제물포구"로 줄인다 */
export function nearArea(address: string | null): string {
  const [first = '', second = '', third = ''] = address?.trim().split(/\s+/) ?? [];
  const city = first.match(/^(..)(특별시|광역시|특별자치시)$/);
  if (city) return `${city[1]} ${second}`.trim();
  return [second || first, /[읍면동가]$/.test(third) && third].filter(Boolean).join(' ');
}
