type Corner = { lat(): number; lng(): number };

// 핀 API에 보낼 범위. 지도를 아주 작게 하면 세계 밖까지 나오는데, 서버는 그런 범위를 받지 않는다
export function pinQuery(bounds: { getSW(): Corner; getNE(): Corner }, work: string | null): string {
  const within = (n: number, max: number) => String(Math.min(max, Math.max(-max, n)));
  const sw = bounds.getSW();
  const ne = bounds.getNE();
  return new URLSearchParams({
    south: within(sw.lat(), 90),
    west: within(sw.lng(), 180),
    north: within(ne.lat(), 90),
    east: within(ne.lng(), 180),
    // 주소를 잘못 고쳐 번호가 아니면 없는 것으로 본다
    ...(work && /^\d{1,9}$/.test(work) && { workId: work }),
  }).toString();
}
