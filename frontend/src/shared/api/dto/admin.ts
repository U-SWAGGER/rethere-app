import type { Channel, Screen } from '@/shared/config';
import type { Access, Check } from './place';
import type { OpenRequest } from './request';
import type { PlaceReason, ReviewReason } from './review';

// GET /api/admin/requests. 끝나지 않은 것만 있다
export type AdminRequest = Omit<OpenRequest, 'mine'> & {
  link: string | null;
  status: 'WAITING' | 'SEARCHING';
  createdAt: string;
};

// GET /api/admin/news. 관리자만 본다. agreed는 지금 보내면 받을 사람 수, people은 받은 사람 수다
export type AdminNews = {
  agreed: number;
  sent: { id: number; title: string; note: string; path: string; sentAt: string; people: number }[];
};

type Counts = { days7: number; days30: number; days90: number };

// GET /api/admin/visits. 관리자만 본다. agreed는 지금 동의한 사람 수이고, 많이 본 것이 앞이다.
// screens는 동의한 회원, guests와 channels는 로그인하지 않은 사람이 연 횟수다. 꼬리표가 없으면 NONE이다.
// signups는 끝난 주의 채널별 가입 수다. week는 월요일이고, 동의하지 않았거나 꼬리표가 없으면 UNKNOWN이다
export type AdminVisits = {
  agreed: number;
  screens: ({ screen: Screen } & Counts)[];
  guests: ({ screen: Screen } & Counts)[];
  channels: ({ channel: Channel | 'NONE' } & Counts)[];
  signups: { week: string; channel: Channel | 'UNKNOWN'; signups: number }[];
};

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
