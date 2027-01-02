import type { Trip } from '@/shared/api';

export type Form = { title: string; start: string; end: string };
export type Field = keyof Form;

/** 처음 채울 값. 하루 여행은 오는 날을 비워 둔다. 채워 두면 가는 날만 바꿀 때 오는 날이 더 빨라진다 */
export const firstForm = (trip?: Trip): Form => ({
  title: trip?.title ?? '',
  start: trip?.startDate ?? '',
  end: trip && trip.endDate !== trip.startDate ? trip.endDate : '',
});

/** 고쳐야 할 칸. newTripError가 까닭을 준 뒤에만 부른다. 차례가 같아야 한다 */
export const wrongField = ({ title, start }: Form): Field => (!title.trim() ? 'title' : !start ? 'start' : 'end');
