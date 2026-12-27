import type { AdminPlace } from './api';

// 운영 화면에서 서버의 값 대신 보여줄 글자

/** 앞의 둘은 리뷰로 확인한 날이 있어야 "방문 가능"으로 보인다 */
export const STATES: Record<AdminPlace['state'], string> = {
  자유: '방문 가능',
  '유료·예약': '방문 가능 (유료·예약)',
  사유지: '사유지',
  통제: '통제',
  불가: '방문 불가',
  모름: '확인 중',
  '없어진 촬영지': '없어진 촬영지',
};

export const LEVELS: Record<AdminPlace['locationVisibility'], string> = {
  EXACT: '정확히 공개',
  AREA_ONLY: '동네까지만',
  HIDDEN: '알리지 않음',
};
