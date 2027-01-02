import type { PlaceReviews } from '@/shared/api';

export type PlaceRef = { id: number; name: string };
export type Recent = { place: PlaceRef; review: PlaceReviews['items'][number] };

/** 장소마다 받은 리뷰를 모아 최근에 방문한 것부터 n개 고른다 */
export function pickRecent(got: { place: PlaceRef; items: PlaceReviews['items'] }[], n: number): Recent[] {
  return got
    .flatMap(({ place, items }) => items.map((review) => ({ place, review })))
    .sort((a, b) => b.review.visitedOn.localeCompare(a.review.visitedOn) || b.review.id - a.review.id)
    .slice(0, n);
}
