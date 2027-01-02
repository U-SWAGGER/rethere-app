import type { TripChange } from '@/shared/api';

const WHAT = { PLAN: '일정을', MEMO: '메모를', EXPENSE: '정산에서 지출을' };
const DID = { ADDED: '추가했어요', EDITED: '수정했어요', REMOVED: '삭제했어요' };

/** 예: 하린 님이 정산에서 지출을 수정했어요. 탈퇴한 사람은 이름이 null이다 */
export const tripChangeText = ({ name, area, action }: Pick<TripChange, 'name' | 'area' | 'action'>) =>
  `${name === null ? '탈퇴한 일행이' : `${name} 님이`} ${WHAT[area]} ${DID[action]}`;
