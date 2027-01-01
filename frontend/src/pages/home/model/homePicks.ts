import type { WorkDetail, WorkItem, WorkPlace } from '@/shared/api';

// 첫 화면에 고정으로 보여줄 작품과 장소 (#252). 영진해변은 [결정, 2026-12-28], 나머지는 [제안, 2027-01-01]이다. 바꿀 때는 여기만 고친다.
// 번호는 데이터 저장소가 준 것이라 바뀌지 않는다 (contracts/README.md)

/** 도깨비 */
export const PINNED_WORK = 1;
/** 영진해변, 넓은들 학원농장, 월정사 전나무 숲길, 한미서점 */
export const PINNED_PLACES = [2, 48, 5, 36];

/** 고정한 작품을 맨 앞에 두고, 나머지는 받은 순서다. 목록에 없으면 따로 받은 것을 쓴다 */
export function pickWorks(top: WorkItem[], pinned: WorkDetail | undefined, n: number): WorkItem[] {
  const first = top.find((w) => w.id === PINNED_WORK) ?? (pinned && toItem(pinned));
  return (first ? [first, ...top.filter((w) => w.id !== first.id)] : top).slice(0, n);
}

function toItem({ id, title, type, year, places }: WorkDetail): WorkItem {
  return { id, title, type, year, placeCount: places.length };
}

/**
 * 한 작품의 장소에서 n곳을 고른다. 고정한 곳은 받은 순서와 출입 상태에 상관없이 정한 순서로 나온다.
 * 받지 못한 곳이 있으면 다른 곳으로 채운다. 채울 때는 주소가 있는 곳만, 방문 가능한 곳을 먼저 고른다
 */
export function pickPlaces(places: WorkPlace[], n: number): WorkPlace[] {
  const pinned = PINNED_PLACES.flatMap((id) => places.find((p) => p.id === id) ?? []);
  const rest = places.filter((p) => p.address && !pinned.includes(p));
  const open = rest.filter((p) => p.visitState === 'OPEN');
  return [...pinned, ...open, ...rest.filter((p) => !open.includes(p))].slice(0, n);
}

/** 첫 화면에 무엇을 보여줄지. 로그인했는지 아직 모르면 기다린다. 로그인했어도 가입을 끝내지 않았으면 랜딩이다 */
export function whichHome(me: { joined: boolean } | null | undefined): 'wait' | 'landing' | 'home' {
  if (me === undefined) return 'wait';
  return me?.joined ? 'home' : 'landing';
}
