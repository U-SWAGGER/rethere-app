// 시험용 회원 한 사람. 쿠키와 CSRF 토큰을 들고 다닌다. 시험용 서비스의 http://localhost로만 보낸다
export const BASE = 'http://localhost';

export class Member {
  constructor(cookies = {}) {
    this.cookies = cookies;
  }

  get cookie() {
    return Object.entries(this.cookies).map(([k, v]) => `${k}=${v}`).join('; ');
  }

  async send(method, path, body, more = {}) {
    const headers = { cookie: this.cookie, ...more.headers };
    if (method !== 'GET') headers['x-xsrf-token'] = this.cookies['XSRF-TOKEN'];
    if (body !== undefined) headers['content-type'] = 'application/json';
    const res = await fetch(BASE + path, {
      method, headers, redirect: 'manual', signal: more.signal, body: body === undefined ? undefined : JSON.stringify(body),
    });
    for (const line of res.headers.getSetCookie()) {
      const [, name, value] = line.match(/^([^=]+)=([^;]*)/);
      if (value) this.cookies[name] = value;
      else delete this.cookies[name];
    }
    return res;
  }

  /** 답이 2xx가 아니면 멈춘다. 준비할 때 쓴다 */
  async must(method, path, body) {
    const res = await this.send(method, path, body);
    const text = await res.text();
    if (!res.ok) throw new Error(`${method} ${path}: ${res.status} ${text.slice(0, 200)}`);
    return text ? JSON.parse(text) : undefined;
  }

  /** 진짜와 같은 길로 로그인한다. 카카오의 화면만 건너뛴다 */
  async login(number) {
    const start = await this.send('GET', '/api/login/kakao');
    const to = new URL(start.headers.get('location'));
    if (to.hostname !== 'kakao') throw new Error(`가짜 카카오가 아닌 곳으로 보낸다: ${to.hostname}`);
    const back = new URL(to.searchParams.get('redirect_uri'));
    const done = await this.send('GET', `${back.pathname}?code=${number}&state=${encodeURIComponent(to.searchParams.get('state'))}`);
    if (!done.headers.get('location')?.endsWith('/login/done')) throw new Error(`로그인하지 못했다: ${done.status} ${done.headers.get('location')}`);
    await this.must('GET', '/api/me');
  }
}
