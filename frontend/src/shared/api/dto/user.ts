// 로그인 회사의 이름
export const PROVIDER = { KAKAO: '카카오', GOOGLE: '구글', NAVER: '네이버' };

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

// GET /api/friends. code는 내 친구 코드, id는 사용자가 아니라 친구 관계의 번호다
export type Friends = {
  code: string;
  list: { id: number; nickname: string; state: 'RECEIVED' | 'SENT' | 'FRIEND' }[];
};
