/** 한 여행의 가장 긴 날 수 */
export const DAYS_MAX = 31;

/** 새 여행 칸에 적은 것. day는 담을 날이고, 비어 있으면 날짜를 나중에 정한다 */
export type NewTrip = { title: string; start: string; end: string; day: string };

/** 만들 수 없으면 까닭을 준다. length는 가는 날부터 오는 날까지의 날 수다. 서버도 다시 확인한다 */
export function newTripError({ title, start, end }: NewTrip, length: number): string | undefined {
  if (!title.trim()) return '여행 이름을 적어 주세요.';
  if (!start) return '가는 날을 골라 주세요.';
  if (end && end < start) return '오는 날이 가는 날보다 빨라요.';
  if (length > DAYS_MAX) return `여행은 ${DAYS_MAX}일까지 만들 수 있어요.`;
}

/** 담을 날을 물을지. 하루 여행은 고를 날이 하나뿐이라 묻지 않는다 */
export const canPickDay = (length: number) => length > 1 && length <= DAYS_MAX;

/** 담을 날. null이면 "날짜를 안 정한 곳"에 넣는다 */
export const dayOfNew = ({ day }: NewTrip, length: number) => (canPickDay(length) ? Number(day) || null : 1);
