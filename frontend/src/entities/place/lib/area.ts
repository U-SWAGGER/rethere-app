/** "서울특별시 광진구 …"를 "서울특별시 광진구"로 줄인다. 주소가 없으면 undefined다 */
export function area(address: string | null): string | undefined {
  const short = address?.trim().split(/\s+/).slice(0, 2).join(' ');
  return short || undefined;
}
