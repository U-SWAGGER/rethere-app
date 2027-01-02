import type { Access, ClosedDays, VisitState } from './place';
import type { Answer, Tag } from './review';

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

// CLOSED는 매주 쉬는 요일과 날짜가 겹치는 것, RESTRICTED는 사유지나 통제다
export type Warning = 'CLOSED' | 'RESTRICTED';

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

// GET, POST /api/shared/{키}/edit-request. 보기 링크로 들어온 사람의 편집 요청. tripId는 이미 일행일 때만 있다
export type MyEditRequest = {
  state: 'NONE' | 'PENDING' | 'REJECTED' | 'JOINED';
  canAsk: boolean;
  tripId?: number;
};

// GET /api/trips/{id}/edit-requests. 만든 사람만 본다. id는 사용자가 아니라 요청의 번호다
export type EditRequest = { id: number; nickname: string; tag: string; requestedAt: string };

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
  // 이름만 적은 사람과 탈퇴한 사람은 없다. 공개되는 화면에는 보이지 않는다
  tag?: string;
  status: 'NAME_ONLY' | 'INVITED' | 'JOINED' | 'LEFT';
  inSettlement: boolean;
  owner: boolean;
  me: boolean;
  // 이 사람이 자기라고 한, 이름만 적은 사람의 번호. 만든 사람의 확인을 기다릴 때만 있다
  linkToId?: number;
  // 나갔지만 정산에 남은 사람을 다시 불러서 답을 기다릴 때만 있다
  reinvited?: true;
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

// GET /api/trips/{id}/settlement. 번호는 모두 사용자가 아니라 일행의 번호다
export type Settlement = {
  revision: number;
  total: number;
  memberCount: number;
  perPerson: number;
  // 0이 아니면 보낼 돈을 계산하지 않은 것이라 transfers가 비어 있다
  missingPayers: number;
  // 정산에서 빠졌으면 members에 없다
  me: number;
  members: { id: number; name: string; status: 'NAME_ONLY' | 'JOINED' | 'LEFT' }[];
  transfers: { fromId: number; toId: number; amount: number }[];
};
