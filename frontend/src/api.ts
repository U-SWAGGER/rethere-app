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

// GET /api/me
export type Me = {
  id: number;
  nickname: string | null;
  joined: boolean;
  admin: boolean;
  providers: ('KAKAO' | 'GOOGLE' | 'NAVER')[];
};

// GET /api/works
export type WorkList = {
  items: {
    id: number;
    title: string;
    type: '드라마' | '영화';
    year: number | null;
    placeCount: number;
  }[];
};
