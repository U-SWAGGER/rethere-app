import type { SearchResult } from '@/shared/api';

// 작품은 처음에 조금만 그리고, "더 보기"를 누를 때마다 늘린다. "서울"로 찾으면 150편이 넘는다
export const FIRST_WORKS = 10;
export const MORE_WORKS = 20;

export type Tab = '' | 'works' | 'places';

/** 주소의 t. 모르는 값이면 전체다 */
export const readTab = (t: string | null): Tab => (t === 'works' || t === 'places' ? t : '');

/** 나눠 보기 단추. 찾은 수를 함께 적는다 */
export function tabs({ works, places }: SearchResult): { value: Tab; label: string }[] {
  return [
    { value: '', label: `전체 ${works.length + places.length}` },
    { value: 'works', label: `작품 ${works.length}` },
    { value: 'places', label: `장소 ${places.length}` },
  ];
}
