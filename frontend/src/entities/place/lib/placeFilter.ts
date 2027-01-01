// 지도 목록의 조건. 주소와 API(GET /api/places)가 같은 이름을 쓴다
export const STATES = [
  { value: '', label: '전체' },
  { value: 'OPEN', label: '방문 가능' },
  { value: 'WAITING', label: '확인 중' },
  { value: 'CLOSED', label: '갈 수 없는 곳' },
] as const;

export type PlaceFilter = { q: string; region: string; state: string; work: string };

export function readPlaceFilter(params: URLSearchParams): PlaceFilter {
  const state = params.get('state') ?? '';
  const work = params.get('work') ?? '';
  return {
    q: (params.get('q') ?? '').slice(0, 50),
    region: params.get('region') ?? '',
    state: STATES.some((s) => s.value === state) ? state : '',
    // 주소를 잘못 고쳐 번호가 아니면 없는 것으로 본다
    work: /^\d{1,9}$/.test(work) ? work : '',
  };
}

function query(f: PlaceFilter, workName: string) {
  return new URLSearchParams({
    ...(f.q.trim() && { q: f.q }),
    ...(f.region && { region: f.region }),
    ...(f.state && { state: f.state }),
    ...(f.work && { [workName]: f.work }),
  }).toString();
}

export const pageQuery = (f: PlaceFilter) => query(f, 'work');
export const apiQuery = (f: PlaceFilter) => query(f, 'workId');
