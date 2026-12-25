// API를 부른다. 성공이 아니면 상태 코드를 담은 ApiError를 던진다
export class ApiError extends Error {
  constructor(public status: number) {
    super(`API ${status}`);
  }
}

export async function api<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  // 서버가 준 토큰을 그대로 돌려보낸다. 다른 사이트는 이 쿠키를 읽지 못한다
  const token = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1];
  const res = await fetch(path, {
    method,
    headers: {
      ...(body !== undefined && { 'Content-Type': 'application/json' }),
      ...(method !== 'GET' && token && { 'X-XSRF-TOKEN': decodeURIComponent(token) }),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!res.ok) throw new ApiError(res.status);
  return res.status === 204 ? (undefined as T) : res.json();
}

// 로그인 회사의 이름
export const PROVIDER = { KAKAO: '카카오', GOOGLE: '구글', NAVER: '네이버' };

// GET /api/friends. code는 내 친구 코드, id는 사용자가 아니라 친구 관계의 번호다
export type Friends = {
  code: string;
  list: { id: number; nickname: string; state: 'RECEIVED' | 'SENT' | 'FRIEND' }[];
};

// GET /api/me
export type Me = {
  id: number;
  nickname: string | null;
  joined: boolean;
  admin: boolean;
  providers: (keyof typeof PROVIDER)[];
};

// GET /api/trips. 날짜는 "2027-01-14" 모양이고, 하루 여행이면 두 날짜가 같다
export type Trip = { id: number; title: string; startDate: string; endDate: string };

// GET /api/works
export type WorkItem = {
  id: number;
  title: string;
  type: '드라마' | '영화';
  year: number | null;
  placeCount: number;
};
export type WorkList = { items: WorkItem[] };

// GET /api/works/{id}. 없는 작품과 보여줄 장소가 없는 작품은 404다
export type VisitState = 'OPEN' | 'WAITING' | 'BLOCKED' | 'GONE';
export type WorkPlace = {
  id: number;
  name: string;
  address: string | null;
  visitState: VisitState;
  access: '자유' | '유료·예약' | '사유지' | '통제' | '불가' | '모름';
  lastCheckedOn: string | null;
  locationOpen: boolean;
  checked: boolean;
  scenes: string[];
};
export type WorkDetail = {
  id: number;
  title: string;
  type: '드라마' | '영화';
  year: number | null;
  places: WorkPlace[];
};
