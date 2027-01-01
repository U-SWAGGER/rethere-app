import type { MyReview } from '@/shared/api';

/** 달마다 묶는다. 순서는 그대로 둔다. 예: 2027년 1월 */
export function byMonth<R extends { visitedOn: string }>(list: R[]): { month: string; items: R[] }[] {
  const months = new Map<string, R[]>();
  for (const r of list) {
    const m = r.visitedOn.slice(0, 7);
    months.set(m, [...(months.get(m) ?? []), r]);
  }
  return [...months].map(([m, items]) => ({ month: `${+m.slice(0, 4)}년 ${+m.slice(5)}월`, items }));
}

/** 거르기에 넣을 작품. 여러 번 나와도 하나만 준다 */
export function worksOf(list: Pick<MyReview, 'works'>[]): { id: number; title: string }[] {
  const works = new Map(list.flatMap((r) => r.works).map((w) => [w.id, w]));
  return [...works.values()].sort((a, b) => a.title.localeCompare(b.title, 'ko'));
}
