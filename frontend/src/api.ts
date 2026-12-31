import type { PlaceReason, ReviewReason } from './report';
import type { Answer, Tag } from './review';
import type { Screen } from './screens';

// API를 부른다. 성공이 아니면 상태 코드를 담은 ApiError를 던진다
export class ApiError extends Error {
  constructor(
    public status: number,
    // 422일 때만 읽는다. 일정에 넣기 전에 물어볼 경고다
    public warnings: Warning[] = [],
  ) {
    super(`API ${status}`);
  }
}

export async function api<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  // 서버가 준 토큰을 그대로 돌려보낸다. 다른 사이트는 이 쿠키를 읽지 못한다
  const token = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1];
  const res = await fetch(path, {
    method,
    headers: {
      // 사진(Blob)의 종류는 브라우저가 적는다
      ...(body !== undefined && !(body instanceof Blob) && { 'Content-Type': 'application/json' }),
      ...(method !== 'GET' && token && { 'X-XSRF-TOKEN': decodeURIComponent(token) }),
    },
    body: body === undefined || body instanceof Blob ? body : JSON.stringify(body),
  });
  if (!res.ok) throw new ApiError(res.status, res.status === 422 ? (await res.json()).warnings : []);
  return res.status === 204 ? (undefined as T) : res.json();
}

// 로그인 회사의 이름
export const PROVIDER = { KAKAO: '카카오', GOOGLE: '구글', NAVER: '네이버' };

// GET /api/friends. code는 내 친구 코드, id는 사용자가 아니라 친구 관계의 번호다
export type Friends = {
  code: string;
  list: { id: number; nickname: string; state: 'RECEIVED' | 'SENT' | 'FRIEND' }[];
};

// GET /api/notifications. 최근 50개다. title은 여행, 작품, 장소의 이름이나 소식의 제목, actorName은 알림을 일으킨 사람이다
export type Notification = {
  id: number;
  type: 'REVIEW_REQUEST' | 'FRIEND_REQUEST' | 'TRIP_INVITE' | 'TRIP_JOINED' | 'TRIP_EDITED' | 'TRIP_HANDED_OVER' | 'ANNIVERSARY' | 'REQUEST_DONE' | 'REQUEST_CLOSED' | 'NEWS' | 'NEWS_AGREED';
  targetId: number;
  title: string | null;
  logKey: string | null; // 리뷰 요청에만 있다
  note: string | null; // note와 path는 새 소식에만 있다
  path: string | null;
  actorName: string | null;
  at: string;
  read: boolean;
};

// GET /api/requests. 찾는 중인 요청만 있다. mine은 나도 기다리는지다
export type OpenRequest = {
  id: number;
  workTitle: string;
  episode: string | null;
  scene: string;
  waiting: number;
  mine: boolean;
};

// GET /api/me/requests. 올린 장소를 그 뒤에 숨겼으면 DONE이어도 placeId가 null이다
export type MyRequest = {
  id: number;
  workTitle: string;
  episode: string | null;
  scene: string;
  status: 'WAITING' | 'SEARCHING' | 'DONE' | 'CLOSED';
  closeReason: 'NOT_FOUND' | 'HOME' | null;
  placeId: number | null;
  requestedAt: string;
};

// GET /api/admin/requests. 끝나지 않은 것만 있다
export type AdminRequest = Omit<OpenRequest, 'mine'> & {
  link: string | null;
  status: 'WAITING' | 'SEARCHING';
  createdAt: string;
};

// GET /api/me/notification-settings. newsAgreedAt은 새 소식을 받겠다고 한 때이고, 받지 않으면 null이다
export type NotificationSettings = { reviewRequest: boolean; tripEdited: boolean; newsAgreedAt: string | null };
// PATCH /api/me/notification-settings. 바꿀 것만 보낸다
export type NotificationChange = { reviewRequest?: boolean; tripEdited?: boolean; news?: boolean };

// GET /api/admin/news. 관리자만 본다. agreed는 지금 보내면 받을 사람 수, people은 받은 사람 수다
export type AdminNews = {
  agreed: number;
  sent: { id: number; title: string; note: string; path: string; sentAt: string; people: number }[];
};

// GET /api/me
export type Me = {
  id: number;
  nickname: string | null;
  joined: boolean;
  admin: boolean;
  providers: (keyof typeof PROVIDER)[];
  mapConsent: boolean;
  usageConsent: boolean; // 이용 기록 분석에 동의했는가
};

// GET /api/admin/visits. 관리자만 본다. agreed는 지금 동의한 사람 수이고, 많이 본 화면이 앞이다
export type AdminVisits = {
  agreed: number;
  screens: { screen: Screen; days7: number; days30: number; days90: number }[];
};

// GET /api/trips. 날짜는 "2027-01-14" 모양이고, 하루 여행이면 두 날짜가 같다. owner는 내가 만든 사람인지다.
// placeCount는 담은 촬영지의 수다. 숙소나 식사는 세지 않는다
export type Trip = {
  id: number;
  title: string;
  startDate: string;
  endDate: string;
  owner: boolean;
  placeCount: number;
};

// GET /api/trips/{id}. 날짜와 순서대로 온다. day와 date가 null이면 날짜를 안 정한 것이고 맨 뒤에 있다.
// 촬영지가 아니면(kind가 PLACE가 아니면) placeId, visitState, access, 좌표가 null이다.
// hidden이면 "볼 수 없는 장소"다. name까지 null이고 memo만 있을 수 있다
export type TripPlace = {
  id: number;
  day: number | null;
  date: string | null;
  time: string | null;
  kind: 'PLACE' | 'LODGING' | 'MEAL' | 'ETC';
  hidden: boolean;
  placeId: number | null;
  name: string | null;
  visitState: VisitState | null;
  access: Access | null;
  latitude: number | null;
  longitude: number | null;
  memo: string | null;
  // null이면 휴무일을 모른다. 촬영지가 아니거나 hidden이어도 null이다
  closedDays: ClosedDays | null;
  // 지금 날짜에 알릴 경고와, 보고 그대로 두기로 했는지
  warnings: Warning[];
  warningChecked: boolean;
};
// CLOSED는 매주 쉬는 요일과 날짜가 겹치는 것, RESTRICTED는 사유지나 통제다
export type Warning = 'CLOSED' | 'RESTRICTED';
/** 확인 아이콘. 공식, 비공식(관리자 인증), 미분류다. 위치를 공개하지 않는 곳은 붙이지 않아서 null이다 */
export type Check = 'OFFICIAL' | 'UNOFFICIAL' | 'UNVERIFIED';
export type ClosedDays = { days: string; checked: string };
// edited는 일정을 마지막으로 고친 때와 사람이다. 만든 뒤에 고치지 않았으면 null이고, 탈퇴한 사람이면 name이 null이다
export type TripDetail = Trip & {
  edited: { at: string; name: string | null; me: boolean } | null;
  // 내 여행 기록의 주소에 쓴다. 일행마다 다르다
  logKey: string;
  places: TripPlace[];
};

// GET /api/shared/{키}. 로그인하지 않아도 본다. 숙소, 기타, 볼 수 없는 장소, 공유 메모, 일행 이름은 오지 않는다. 촬영지에 적은 memo는 온다
export type SharedPlace = Pick<
  TripPlace,
  | 'day'
  | 'date'
  | 'time'
  | 'placeId'
  | 'name'
  | 'visitState'
  | 'access'
  | 'latitude'
  | 'longitude'
  | 'closedDays'
  | 'memo'
> & { kind: 'PLACE' | 'MEAL' };
export type SharedTrip = Pick<Trip, 'title' | 'startDate' | 'endDate'> & { places: SharedPlace[] };

// GET /api/logs/{키}. 로그인하지 않아도 본다. 먼저 방문한 것부터 온다. 다른 사람에게는 mine이 null이고,
// 리뷰가 하나도 없으면 title만 있다. then은 보고 온 작품의 장면 설명이다
export type TripLog = {
  title: string;
  nickname: string | null;
  startDate: string | null;
  endDate: string | null;
  copyable: boolean;
  reviews: {
    placeId: number;
    name: string;
    address: string | null;
    visitedOn: string;
    rating: number;
    status: Answer | null;
    works: string[];
    tags: Tag[];
    content: string | null;
    edited: boolean;
    photos: number[];
    then: { year: number | null; text: string } | null;
  }[];
  // 내 기록일 때만 있다. waiting은 날짜가 지났는데 아직 리뷰를 쓰지 않은 곳이다
  mine: { tripId: number; waiting: { placeId: number; name: string }[] } | null;
};

// GET /api/trips/{id}/memos. 먼저 적은 것이 앞이다
export type Memo = { id: number; content: string; checked: boolean; authorName: string };

// GET /api/trips/{id}/changes. 나중에 한 것부터 30줄까지다. 탈퇴한 사람이면 name이 null이다
export type TripChange = {
  id: number;
  name: string | null;
  area: 'PLAN' | 'MEMO' | 'EXPENSE';
  action: 'ADDED' | 'EDITED' | 'REMOVED';
  at: string;
};

// GET /api/trips/{id}/members. id는 사용자가 아니라 일행의 번호다. inSettlement가 참인 사람만 낸 사람으로 고를 수 있다
export type TripMember = {
  id: number;
  name: string;
  status: 'NAME_ONLY' | 'INVITED' | 'JOINED' | 'LEFT';
  inSettlement: boolean;
  owner: boolean;
  me: boolean;
  // 이 사람이 자기라고 한, 이름만 적은 사람의 번호. 만든 사람의 확인을 기다릴 때만 있다
  linkToId?: number;
};

// GET /api/trips/{id}/expenses의 items. 나중에 적은 것이 앞이다. payerId는 일행의 번호다
export type Expense = {
  id: number;
  name: string;
  amount: number;
  payerId: number | null;
  payerName: string | null;
  spentOn: string | null;
  memo: string | null;
};

// GET /api/works. 조건은 workFilter.ts에 있다. 한 쪽에 10편이다
export type WorkItem = {
  id: number;
  title: string;
  type: '드라마' | '영화';
  year: number | null;
  placeCount: number;
};
export type WorkList = { items: WorkItem[]; total: number; pages: number };

// GET /api/works/{id}. 없는 작품과 보여줄 장소가 없는 작품은 404다
export type VisitState = 'OPEN' | 'WAITING' | 'BLOCKED' | 'GONE';
export type Access = '자유' | '유료·예약' | '사유지' | '통제' | '불가' | '모름';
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

// GET /api/places/{id}/reviews?page=. 최근에 방문한 것부터 10개씩이다. answers는 고른 사람이 있는 것만 있다.
// mine은 내가 쓴 리뷰인지다. 로그인하지 않았으면 모두 false다
export type PlaceReviews = {
  total: number;
  average: number | null;
  answers: Partial<Record<Answer, number>>;
  items: {
    id: number;
    nickname: string;
    visitedOn: string;
    rating: number;
    status: Answer | null;
    works: string[];
    tags: Tag[];
    content: string | null;
    edited: boolean;
    mine: boolean;
    photos: number[]; // GET /api/photos/{번호}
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

// GET /api/places. 조건은 placeFilter.ts에 있다. 지도의 목록과 핀이 함께 쓴다
export type PlaceList = {
  items: PlaceItem[];
  /** 상태를 고르기 전의 수 */
  counts: { OPEN: number; WAITING: number; CLOSED: number };
  regions: string[];
  work: { id: number; title: string } | null;
};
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

/** 핀을 찍을 수 있는 장소 */
export type MapPin = PlaceItem & { latitude: number; longitude: number };

// GET /api/admin/places. 관리자만 본다. 숨긴 장소도 있다. locationVisibility가 EXACT일 때만 주소를 고친다
export type AdminPlace = {
  id: number;
  name: string;
  address: string | null;
  state: Access | '없어진 촬영지';
  lastCheckedOn: string | null;
  locationVisibility: 'EXACT' | 'AREA_ONLY' | 'HIDDEN';
  notice: string | null;
  hidden: boolean;
  check: Check;
  hasOfficial: boolean; // 공식 자료가 있는지. 있으면 비공식을, 없으면 공식을 붙일 수 없다
};

// GET /api/admin/checks. 리뷰에서 "그대로예요"가 아닌 응답 가운데 아직 처리하지 않은 것이다. 먼저 들어온 것이 앞이다.
// open이 거짓이면 장소 화면이 열리지 않는다. note는 "기타"에 적은 한 줄, content는 리뷰의 글이고 지웠으면 null이다
export type AdminCheck = {
  id: number;
  placeId: number;
  placeName: string;
  state: AdminPlace['state'];
  open: boolean;
  answer: 'CHANGED' | 'GONE' | 'WRONG_LOCATION' | 'OTHER';
  note: string | null;
  content: string | null;
  checkedOn: string;
};

// GET /api/admin/reports. 대기 중인 리뷰 신고와 고치기 요청이다. 먼저 들어온 것이 앞이다. 보낸 사람은 없다.
// 리뷰 신고에는 리뷰의 값이 있고, 고치기 요청에는 없다(null). open이 거짓이면 장소 화면이 열리지 않는다
export type AdminReport = {
  id: number;
  createdAt: string;
  placeId: number;
  placeName: string;
  open: boolean;
} & (
  | {
      reviewId: number;
      reason: ReviewReason;
      note: null;
      userId: number;
      nickname: string;
      visitedOn: string;
      rating: number;
      content: string | null;
    }
  | { reviewId: null; reason: PlaceReason; note: string | null }
);

// GET /api/admin/users?q=. 관리자만 본다. q가 비어 있으면 정지한 계정만 온다. blockedAt과 blockedReason은 정지했을 때만 있다
export type AdminUser = {
  id: number;
  nickname: string;
  joinedAt: string;
  admin: boolean;
  blockedAt: string | null;
  blockedReason: string | null;
};

// GET /api/admin/changes?placeId=. 최근에 고친 것이 앞이다. who는 고친 사람이고 탈퇴했으면 null이다.
// masked는 위치를 숨기면서 지운 주소다
export type PlaceChange = {
  id: number;
  changedAt: string;
  who: string | null;
  field: 'NAME' | 'ADDRESS' | 'STATE' | 'LOCATION' | 'NOTICE' | 'CHECK';
  before: string | null;
  after: string | null;
  masked: boolean;
  canUndo: boolean;
};
