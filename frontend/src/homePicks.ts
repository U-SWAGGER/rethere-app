import type { PlaceItem, WorkItem } from './api';

// 첫 화면(#17)에 고정으로 보여줄 작품과 장소.
// 누가 고를지 팀이 아직 정하지 않았다(결정 목록 "첫 화면에 보여 줄 작품과 장소를 누가 고를까요?").
// 정하기 전에는 촬영지가 가장 많은 작품과 그 작품의 장소를 쓴다. 정해지면 이 파일만 바꾼다

/** 촬영지가 많은 순서로 받은 작품에서 앞의 n편 */
export function pickWorks(top: WorkItem[], n: number): WorkItem[] {
  return top.slice(0, n);
}

/**
 * 한 작품의 장소(`/api/places?workId=`)에서 n곳을 고른다.
 * 주소를 내보내지 않는 장소는 첫 화면의 큰 자리에 어울리지 않아서 뺀다. 방문 가능한 곳을 앞에 두고, 나머지는 받은 순서다
 */
export function pickPlaces(places: PlaceItem[], n: number): PlaceItem[] {
  const shown = places.filter((p) => p.address);
  return [...shown.filter((p) => p.visitState === 'OPEN'), ...shown.filter((p) => p.visitState !== 'OPEN')].slice(0, n);
}

/** 첫 화면에 무엇을 보여줄지. 로그인했는지 아직 모르면 기다린다. 로그인했어도 가입을 끝내지 않았으면 랜딩이다 */
export function whichHome(me: { joined: boolean } | null | undefined): 'wait' | 'landing' | 'home' {
  if (me === undefined) return 'wait';
  return me?.joined ? 'home' : 'landing';
}
