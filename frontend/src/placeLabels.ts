import type { AdminPlace, Check } from './api';

// 운영 화면에서 서버의 값 대신 보여줄 글자

export const STATES: Record<AdminPlace['state'], string> = {
  자유: '방문 가능',
  '유료·예약': '방문 가능 (유료·예약)',
  사유지: '사유지',
  통제: '통제',
  불가: '방문 불가',
  모름: '확인 중',
  '없어진 촬영지': '없어진 촬영지',
};

// 확인 아이콘 (docs/04 규칙 3). 다른 화면에서도 쓴다
export const CHECKS: Record<Check, { name: string; text: string }> = {
  OFFICIAL: { name: '공식', text: '공식: 지자체·제작사 같은 공식 자료로 확인한 촬영지' },
  UNOFFICIAL: { name: '비공식 (관리자 인증)', text: '비공식: 기사나 블로그를 관리자가 확인한 촬영지' },
  UNVERIFIED: { name: '미분류', text: '미분류: 아직 확인하지 못한 촬영지' },
};

export const LEVELS: Record<AdminPlace['locationVisibility'], string> = {
  EXACT: '정확히 공개',
  AREA_ONLY: '동네까지만',
  HIDDEN: '알리지 않음',
};
