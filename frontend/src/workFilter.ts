// 작품 목록의 조건. 주소와 API가 같은 이름을 쓴다. 주소를 잘못 고친 값은 고르지 않은 것으로 본다
export const TYPES = ['드라마', '영화'];
export const DECADES = [
  { value: '2020', label: '2020년대' },
  { value: '2010', label: '2010년대' },
  { value: '2000', label: '2000년대' },
  { value: '1990', label: '1990년대까지' },
];
export const SORTS = [
  { value: 'places', label: '촬영지 많은 순' },
  { value: 'new', label: '최근 작품부터' },
  { value: 'old', label: '오래된 작품부터' },
  { value: 'title', label: '가나다순' },
];

export type Filter = { q: string; type: string; decade: string; sort: string; page: number };

export function readFilter(params: URLSearchParams): Filter {
  const one = (name: string, allowed: string[], otherwise: string) => {
    const value = params.get(name) ?? '';
    return allowed.includes(value) ? value : otherwise;
  };
  const page = params.get('page') ?? '';
  return {
    q: (params.get('q') ?? '').slice(0, 50),
    type: one('type', TYPES, ''),
    decade: one('decade', DECADES.map((d) => d.value), ''),
    sort: one('sort', SORTS.map((s) => s.value), 'places'),
    page: /^[1-9]\d{0,3}$/.test(page) ? Number(page) : 1,
  };
}

/** 처음 값은 주소에 적지 않는다. 조건이 없으면 빈 글자다 */
export function filterQuery(f: Filter): string {
  return new URLSearchParams({
    ...(f.q.trim() && { q: f.q }),
    ...(f.type && { type: f.type }),
    ...(f.decade && { decade: f.decade }),
    ...(f.sort !== 'places' && { sort: f.sort }),
    ...(f.page > 1 && { page: String(f.page) }),
  }).toString();
}

/** 보여줄 쪽 번호. 처음, 끝, 지금의 앞뒤만 두고 건너뛴 곳은 null이다 */
export function pageNumbers(page: number, pages: number): (number | null)[] {
  const shown = [...new Set([1, page - 1, page, page + 1, pages])].filter((n) => n >= 1 && n <= pages);
  return shown.flatMap((n, i) => {
    const gap = i === 0 ? 1 : n - shown[i - 1];
    // 하나만 건너뛰면 점보다 그 번호가 낫다
    return gap === 1 ? [n] : gap === 2 ? [n - 1, n] : [null, n];
  });
}
