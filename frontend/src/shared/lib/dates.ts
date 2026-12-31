// "2027-01-14" 모양의 날짜를 다룬다. 시간대에 따라 하루가 밀리지 않게 Date로 바꾸지 않고 글자에서 읽는다
export const monthDay = (d: string) => `${+d.slice(5, 7)}월 ${+d.slice(8)}일`;

// 예: 12월 26일 – 27일, 1월 30일 – 2월 2일
export function period(start: string, end: string) {
  if (start === end) return monthDay(start);
  return `${monthDay(start)} – ${start.slice(0, 7) === end.slice(0, 7) ? `${+end.slice(8)}일` : monthDay(end)}`;
}

// 며칠 동안인지. 하루면 1이다
export const countDays = (start: string, end: string) => (Date.parse(end) - Date.parse(start)) / 86_400_000 + 1;

// 여행의 며칠째가 어느 날짜인지. 첫날이 1이다. UTC로만 셈해서 시간대에 따라 밀리지 않는다
export const dayOf = (start: string, day: number) =>
  new Date(Date.parse(start) + (day - 1) * 86_400_000).toISOString().slice(0, 10);

// 한국의 오늘. 기기의 시간대가 달라도 서버와 같은 날이다
export const koreaToday = (now = new Date()) => now.toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' });

export const weekday = (d: string) => `${'일월화수목금토'[new Date(d).getUTCDay()]}요일`;

// 서버가 준 시각을 이 기기의 시간으로 적는다. 예: 1월 3일 오후 7:06
export const until = (instant: string) =>
  new Date(instant).toLocaleString('ko-KR', { month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' });

// 예: 방금, 10분 전, 3시간 전, 2일 전
export function ago(instant: string, now = Date.now()) {
  const minutes = Math.floor((now - Date.parse(instant)) / 60_000);
  if (minutes < 1) return '방금';
  if (minutes < 60) return `${minutes}분 전`;
  const hours = Math.floor(minutes / 60);
  return hours < 24 ? `${hours}시간 전` : `${Math.floor(hours / 24)}일 전`;
}
