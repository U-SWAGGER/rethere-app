import type { ClosedDays } from '@/shared/api';

// 예: 월요일 (2026년 12월 확인). 휴무일은 확인한 때와 함께 보여준다 (docs/11)
export function closedDaysText({ days, checked }: ClosedDays) {
  // 2026-04나 2026-04-15를 "2026년 4월"로 바꾼다. 다른 모양이면 그대로 둔다
  const m = checked.match(/^(\d{4})-(\d{2})(-\d{2})?$/);
  return `${days} (${m ? `${m[1]}년 ${Number(m[2])}월` : checked} 확인)`;
}
