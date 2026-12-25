// "2027-01-14" 모양의 날짜를 다룬다. 시간대에 따라 하루가 밀리지 않게 Date로 바꾸지 않고 글자에서 읽는다
const monthDay = (d: string) => `${+d.slice(5, 7)}월 ${+d.slice(8)}일`;

// 예: 12월 26일 – 27일, 1월 30일 – 2월 2일
export function period(start: string, end: string) {
  if (start === end) return monthDay(start);
  return `${monthDay(start)} – ${start.slice(0, 7) === end.slice(0, 7) ? `${+end.slice(8)}일` : monthDay(end)}`;
}

// 며칠 동안인지. 하루면 1이다
export const countDays = (start: string, end: string) => (Date.parse(end) - Date.parse(start)) / 86_400_000 + 1;
