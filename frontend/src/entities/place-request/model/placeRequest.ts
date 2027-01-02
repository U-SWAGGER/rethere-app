import type { MyRequest } from '@/shared/api';

const squash = (text: string) => text.replace(/\s+/g, '').toLowerCase();

/** 적고 있는 작품 이름과 같은 작품의 요청인가. 두 글자부터 맞춰 본다 */
export function sameWork(title: string, typed: string): boolean {
  const word = squash(typed);
  return word.length > 1 && squash(title).includes(word);
}

export const STEPS = ['요청 받음', '찾는 중', '지도에 올림'];

/** 지금 어느 단계인가. 닫은 요청은 단계 대신 까닭을 보여준다 */
export function progress({ status, closeReason }: Pick<MyRequest, 'status' | 'closeReason'>): {
  step?: number;
  closed?: string;
} {
  if (status === 'CLOSED')
    return { closed: closeReason === 'HOME' ? '누군가 사는 집이라 올리지 않아요' : '장소를 찾지 못했어요' };
  return { step: { WAITING: 0, SEARCHING: 1, DONE: 2 }[status] };
}
