import type { Access, VisitState } from '@/shared/api';

type Visit = { visitState: VisitState; access: Access };

// 방문 상태를 화면의 글자로 바꾼다
export function stateText({ visitState, access }: Visit): string {
  if (visitState === 'OPEN') return access === '유료·예약' ? '방문 가능 (유료·예약)' : '방문 가능';
  if (visitState === 'WAITING') return '확인 중';
  if (visitState === 'GONE') return '없어진 촬영지';
  return access === '불가' ? '방문 불가' : access;
}

// 상태의 색. 화면의 data-s 값이다
export const STATE_TONE: Record<VisitState, string> = { OPEN: 'ok', WAITING: 'wait', BLOCKED: 'gone', GONE: 'gone' };
