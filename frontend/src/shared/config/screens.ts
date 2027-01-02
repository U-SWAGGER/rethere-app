import { matchPath } from 'react-router';

// 방문 수를 세는 화면(#199). 서버에는 앞의 이름만 보낸다. 주소에는 추측할 수 없는 키가 있을 수 있어서 보내지 않는다.
// 이름은 backend의 Screen.java와 같아야 하고, 뒤의 글은 관리자 화면에 보여준다
export const SCREENS = {
  HOME: ['첫 화면', '/'],
  WORKS: ['작품 목록', '/works'],
  WORK: ['작품 상세', '/works/:workId'],
  PLACE: ['장소 상세', '/places/:placeId'],
  MAP: ['지도', '/map'],
  SEARCH: ['찾기', '/search'],
  REVIEW: ['리뷰 쓰기와 고치기', '/places/:placeId/review', '/reviews/:reviewId/edit'],
  REQUEST: ['촬영지 찾기 요청', '/request'],
  TRIPS: ['내 여행', '/records/trips'],
  TRIP_FORM: ['여행 만들기와 고치기', '/trips/new', '/trips/:tripId/edit'],
  TRIP: ['여행 일정', '/trips/:tripId', '/trips/:tripId/pamphlet'],
  SETTLEMENT: ['정산 상세', '/trips/:tripId/settlement'],
  INVITE: ['일행 초대', '/trips/:tripId/invite', '/invites/:key'],
  SHARED_TRIP: ['보기 링크로 연 일정', '/shared/:key'],
  TRIP_LOG: ['여행 기록', '/logs/:key'],
  RECORDS: ['다녀온 곳', '/records'],
  SAVED: ['저장한 곳', '/records/saved'],
  NOTIFICATIONS: ['알림', '/notifications'],
  FRIENDS: ['친구', '/friends'],
  ME: ['내 정보', '/me'],
  RULE: ['확인 기준', '/rule'],
  HELP: ['도움말', '/help'],
} as const;

export type Screen = keyof typeof SCREENS;

/** 주소가 어느 화면인지. 가입, 로그인, 약관, 운영 화면과 없는 주소는 세지 않으므로 undefined다 */
export function screenOf(pathname: string): Screen | undefined {
  // /trips/new는 /trips/:tripId에도 맞는다. 글자 그대로 적은 주소를 먼저 본다
  const found = (Object.keys(SCREENS) as Screen[]).flatMap((screen) =>
    SCREENS[screen].slice(1).filter((path) => matchPath(path, pathname)).map((path) => ({ screen, path })),
  );
  return (found.find(({ path }) => !path.includes(':')) ?? found[0])?.screen;
}
