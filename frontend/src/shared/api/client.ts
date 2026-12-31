import type { Warning } from './dto/trip';

// API를 부른다. 성공이 아니면 상태 코드를 담은 ApiError를 던진다
export class ApiError extends Error {
  constructor(
    public status: number,
    // 422일 때만 읽는다. 일정에 넣기 전에 물어볼 경고다
    public warnings: Warning[] = [],
  ) {
    super(`API ${status}`);
  }
}

export async function api<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  // 서버가 준 토큰을 그대로 돌려보낸다. 다른 사이트는 이 쿠키를 읽지 못한다
  const token = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1];
  const res = await fetch(path, {
    method,
    headers: {
      // 사진(Blob)의 종류는 브라우저가 적는다
      ...(body !== undefined && !(body instanceof Blob) && { 'Content-Type': 'application/json' }),
      ...(method !== 'GET' && token && { 'X-XSRF-TOKEN': decodeURIComponent(token) }),
    },
    body: body === undefined || body instanceof Blob ? body : JSON.stringify(body),
  });
  if (!res.ok) throw new ApiError(res.status, res.status === 422 ? (await res.json()).warnings : []);
  return res.status === 204 ? (undefined as T) : res.json();
}
