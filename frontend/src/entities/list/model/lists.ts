import type { Access, VisitState } from '@/shared/api';

// GET /api/lists. lists의 첫 번째는 늘 기본 목록 "저장한 곳"이고, places는 저장한 곳 전부다. 최근에 저장한 것부터다
export type SavedPlace = {
  placeId: number;
  /** null이면 저장한 뒤에 숨긴 "볼 수 없는 장소"다. 이때는 번호만 있고 뺄 수만 있다 */
  name: string | null;
  address: string | null;
  visitState: VisitState | null;
  access: Access | null;
  lastCheckedOn: string | null;
  works: { id: number; title: string }[];
};
export type PlaceList = { id: number; name: string; isDefault: boolean; placeIds: number[] };
export type Lists = { lists: PlaceList[]; places: SavedPlace[] };

/** 고른 목록과 거기에 든 장소. 고르지 않았거나 없는 목록이면 저장한 곳 전부다 */
export function pickList({ lists, places }: Lists, id: number): { list: PlaceList | undefined; places: SavedPlace[] } {
  const list = lists.find((l) => l.id === id && !l.isDefault);
  return { list, places: list ? places.filter((p) => list.placeIds.includes(p.placeId)) : places };
}
