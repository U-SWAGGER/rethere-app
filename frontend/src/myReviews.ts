import type { Access, VisitState } from './api';
import type { Answer, Tag } from './review';

// GET /api/me/reviews. 최근에 방문한 것부터다. place가 null이면 나중에 숨긴 곳이라 이름도 작품도 오지 않는다.
// 위치를 공개하지 않는 곳은 좌표가 null이다
export type MyReview = {
  id: number;
  visitedOn: string;
  rating: number;
  status: Answer | null;
  statusNote: string | null;
  content: string | null;
  noWork: boolean;
  tags: Tag[];
  edited: boolean;
  place: {
    placeId: number;
    name: string;
    visitState: VisitState;
    access: Access;
    latitude: number | null;
    longitude: number | null;
  } | null;
  works: { id: number; title: string }[];
  photos: number[];
};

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
