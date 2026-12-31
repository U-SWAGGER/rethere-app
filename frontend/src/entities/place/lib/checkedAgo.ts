// 마지막 확인일(YYYY-MM-DD)을 "4달 전 확인됨"으로 바꾼다. 오늘은 보는 사람의 날짜다
export function checkedAgo(date: string, today = new Date()): string {
  const [y, m, d] = date.split('-').map(Number);
  const days = Math.round((Date.UTC(today.getFullYear(), today.getMonth(), today.getDate()) - Date.UTC(y, m - 1, d)) / 86400000);
  // 아직 한 달이 차지 않았으면 하나 뺀다
  const months = (today.getFullYear() - y) * 12 + today.getMonth() - (m - 1) - (today.getDate() < d ? 1 : 0);
  if (days <= 0) return '오늘 확인됨';
  if (months < 1) return `${days}일 전 확인됨`;
  if (months < 12) return `${months}달 전 확인됨`;
  return `${Math.floor(months / 12)}년 전 확인됨`;
}
