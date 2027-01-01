import type { Check } from '@/shared/api';

// 확인 아이콘의 이름과 설명 (docs/04 규칙 3)
export const CHECKS: Record<Check, { name: string; text: string }> = {
  OFFICIAL: { name: '공식', text: '공식: 지자체·제작사 같은 공식 자료로 확인한 촬영지' },
  UNOFFICIAL: { name: '비공식 (관리자 인증)', text: '비공식: 기사나 블로그를 관리자가 확인한 촬영지' },
  UNVERIFIED: { name: '미분류', text: '미분류: 아직 확인하지 못한 촬영지' },
};
