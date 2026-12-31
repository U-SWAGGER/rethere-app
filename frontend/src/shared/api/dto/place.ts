// GET /api/works/{id}. 없는 작품과 보여줄 장소가 없는 작품은 404다
export type VisitState = 'OPEN' | 'WAITING' | 'BLOCKED' | 'GONE';

export type Access = '자유' | '유료·예약' | '사유지' | '통제' | '불가' | '모름';

/** 확인 아이콘. 공식, 비공식(관리자 인증), 미분류다. 위치를 공개하지 않는 곳은 붙이지 않아서 null이다 */
export type Check = 'OFFICIAL' | 'UNOFFICIAL' | 'UNVERIFIED';

export type ClosedDays = { days: string; checked: string };

/** 위치를 공개하지 않는 장소는 좌표가 null이다. works는 5편까지이고 workCount는 모두 센 수다 */
export type PlaceItem = {
  placeId: number;
  name: string;
  address: string | null;
  latitude: number | null;
  longitude: number | null;
  visitState: VisitState;
  access: Access;
  lastCheckedOn: string | null;
  works: { id: number; title: string }[];
  workCount: number;
};

// GET /api/places. 조건은 placeFilter.ts에 있다. 지도의 목록과 핀이 함께 쓴다
export type PlaceList = {
  items: PlaceItem[];
  /** 상태를 고르기 전의 수 */
  counts: { OPEN: number; WAITING: number; CLOSED: number };
  regions: string[];
  work: { id: number; title: string } | null;
};

/** 핀을 찍을 수 있는 장소 */
export type MapPin = PlaceItem & { latitude: number; longitude: number };

// GET /api/places/{id}. 없는 장소와 숨긴 장소는 404다. locationOpen이 거짓이면 이름, 유형, 안내, 동까지의 주소,
// 현재 상태, 작품 이름만 있고 나머지는 null이거나 비어 있다
export type PlaceDetail = {
  id: number;
  name: string;
  type: string | null;
  notice: string | null;
  address: string | null;
  addressOld: boolean;
  gone: boolean;
  visitState: VisitState;
  addable: boolean;
  locationOpen: boolean;
  check: Check | null; // 확인 아이콘. 장소마다 하나다
  latitude: number | null;
  longitude: number | null;
  aliases: string[];
  status: { existence: string; access: Access; business: string; lastCheckedOn: string | null };
  closedDays: ClosedDays | null;
  works: {
    id: number;
    title: string;
    type: '드라마' | '영화' | null;
    year: number | null;
    notice: string | null;
    scenes: string[];
    sources: { type: string; publishedOn: string | null; url: string }[];
  }[];
};

// GET /api/places/{id}/nearby. 30km 안에서 가까운 순서로 3곳까지다. 위치를 공개하지 않는 장소면 비어 있다
export type NearbyList = {
  items: { id: number; name: string; visitState: VisitState; access: Access; distanceMeters: number }[];
};

// GET /api/places/{번호}/parking. distanceMeters는 직선거리다
export type ParkingList = {
  items: {
    id: number;
    name: string;
    address: string | null;
    latitude: number;
    longitude: number;
    distanceMeters: number;
    receivedOn: string;
  }[];
};
