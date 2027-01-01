// 가입할 때 묻는 여섯 가지 (docs/17 5장). 처음부터 체크해 두지 않는다
export const REQUIRED = ['ageOver14', 'terms', 'privacy'] as const;
export const OPTIONAL = ['map', 'news', 'usage'] as const;

export type Agreement = (typeof REQUIRED)[number] | (typeof OPTIONAL)[number];
export type Agreed = Record<Agreement, boolean>;

export const agreeAll = (on: boolean): Agreed => ({ ageOver14: on, terms: on, privacy: on, map: on, news: on, usage: on });

/** 전체 동의. 선택까지 모두 켰을 때만 참이다 */
export const allAgreed = (agreed: Agreed) => [...REQUIRED, ...OPTIONAL].every((key) => agreed[key]);

/** 다음으로 갈 수 있는가. 선택은 보지 않는다 */
export const canJoin = (agreed: Agreed) => REQUIRED.every((key) => agreed[key]);
