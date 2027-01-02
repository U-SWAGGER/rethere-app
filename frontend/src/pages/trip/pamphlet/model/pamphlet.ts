import type { TripPlace } from '@/shared/api';

// 여행 일정을 3단으로 접는 A4 팜플렛으로 만든다(#230). 안쪽면은 소개, 가는 순서, 순서 그림이다

/** 종이 한 장에 넣는 장소의 수. 넘치면 한 장을 더 쓴다 */
export const STOPS_MAX = 10;

export type PamphletPlace = {
  id: number;
  placeId: number | null;
  name: string;
};
export type PamphletDay = { day: number; date: string; places: PamphletPlace[] };
/** 가는 순서의 한 줄. place가 없으면 날짜를 적는 줄이고, free는 그날 갈 곳이 없다는 뜻이다. no는 여행 전체의 차례다 */
export type Row = { day: number; date: string; free: boolean; no: number; place: PamphletPlace | null };

/** 날짜마다 갈 곳. 볼 수 없는 장소처럼 넣지 않을 곳은 부르는 쪽이 canShare로 뺀다. 날짜를 안 정한 곳은 넣지 않는다 */
export const pamphletDays = (dates: string[], places: TripPlace[], canShare: (place: TripPlace) => boolean): PamphletDay[] =>
  dates.map((date, i) => ({
    day: i + 1,
    date,
    places: places
      .filter((p) => p.day === i + 1 && canShare(p))
      .map(({ id, placeId, name }) => ({ id, placeId, name: name! })),
  }));

/** 날마다 더 드는 높이(px). 날 사이의 빈자리와 날짜 줄이다 */
const DAY = 62;
/** "자유 시간" 한 줄의 높이(px) */
const FREE = 36;

/** 가는 순서를 종이마다 나눈다. heights는 장소 번호마다 줄의 높이다. 높이가 room을 넘거나 장소가 STOPS_MAX를 넘으면 다음 장으로 간다 */
export function toSheets(days: PamphletDay[], heights: Map<number, number>, room: number): Row[][] {
  const sheets: Row[][] = [[]];
  let used = 0;
  let count = 0;
  let no = 0;
  for (const { day, date, places } of days) {
    for (const [i, place] of (places.length ? places : [null]).entries()) {
      const height = place ? (heights.get(place.id) ?? 0) : FREE;
      let head = i === 0;
      const need = () => (head ? DAY : 0) + height;
      if (used > 0 && (used + need() > room || (place && count === STOPS_MAX))) {
        sheets.push([]);
        used = 0;
        count = 0;
        // 장이 바뀌면 날짜를 다시 적는다
        head = true;
      }
      const sheet = sheets[sheets.length - 1]!;
      used += need();
      if (head) sheet.push({ day, date, free: !place, no: 0, place: null });
      if (place) {
        sheet.push({ day, date, free: false, no: ++no, place });
        count++;
      }
    }
  }
  return sheets;
}

/** 순서 그림에서 핀 끝의 자리(mm). 실제 위치가 아니다. 비공개 위치가 새지 않게 좌표는 쓰지 않는다 */
export function pinSpots(count: number): { x: number; y: number }[] {
  const across = [27.5, 52.4, 30.7, 52.4, 20.6, 52.1];
  const gap = Math.min(20.6, 127 / Math.max(1, count - 1));
  return Array.from({ length: count }, (_, i) => ({ x: across[i % across.length]!, y: 52.5 + i * gap }));
}

export const MEMO_MAX = 120;
const MEMO_LINES = 6;

/** 메모 칸을 넘지 않게 줄 수를 막는다 */
export const fitMemo = (text: string) => text.split('\n').slice(0, MEMO_LINES).join('\n');
