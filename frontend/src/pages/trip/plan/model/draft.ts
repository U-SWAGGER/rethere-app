import type { TripPlace } from '@/shared/api';

/** 촬영지가 아닌 것의 종류 */
export const KIND = { LODGING: '숙소', MEAL: '식사', ETC: '기타' } as const;
export type Kind = keyof typeof KIND;

export type Fields = { name?: string; kind?: Kind; day?: number | null; time?: string | null; memo?: string | null };

// 적고 있는 글. first는 칸을 열었을 때의 값이고, 저장할 때 이것과 달라진 칸만 보낸다
export type Draft = { name: string; kind?: Kind; day: number | null; time: string; memo: string; first?: Fields };
export const blank: Draft = { name: '', day: null, time: '', memo: '' };
export const draftOf = ({ name, kind, day, time, memo }: TripPlace): Draft => {
  const own = kind === 'PLACE' ? undefined : { name: name!, kind };
  return { name: '', ...own, day, time: time ?? '', memo: memo ?? '', first: { ...own, day, time, memo } };
};

/** 화면에 적을 이름. 담은 뒤에 숨긴 곳은 이름도 오지 않는다 */
export const nameOf = (item: TripPlace) => (item.hidden ? '볼 수 없는 장소' : item.name!);
