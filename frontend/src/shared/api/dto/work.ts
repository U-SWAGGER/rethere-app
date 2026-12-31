import type { Access, Check, VisitState } from './place';

// GET /api/works. 조건은 workFilter.ts에 있다. 한 쪽에 10편이다
export type WorkItem = {
  id: number;
  title: string;
  type: '드라마' | '영화';
  year: number | null;
  placeCount: number;
};

export type WorkList = { items: WorkItem[]; total: number; pages: number };

export type WorkPlace = {
  id: number;
  name: string;
  address: string | null;
  latitude: number | null;
  longitude: number | null;
  visitState: VisitState;
  access: Access;
  lastCheckedOn: string | null;
  locationOpen: boolean;
  check: Check | null;
  scenes: string[];
};

export type WorkDetail = {
  id: number;
  title: string;
  type: '드라마' | '영화';
  year: number | null;
  places: WorkPlace[];
};

// GET /api/search. 위치를 공개하지 않는 장소는 address가 null일 수 있다. 장소의 works는 자르지 않는다
export type SearchPlace = {
  placeId: number;
  name: string;
  address: string | null;
  visitState: VisitState;
  access: Access;
  lastCheckedOn: string | null;
  works: { id: number; title: string }[];
};

export type SearchResult = { works: WorkItem[]; places: SearchPlace[] };
