// 가짜 카카오. 부하 테스트와 화면 시험(infra/e2e.sh)에서만 켠다. 로그인할 사람의 번호를 code에 적어 보내면 그 번호를 돌려준다
import { createServer } from 'node:http';

const json = (res, body) => res.writeHead(200, { 'content-type': 'application/json' }).end(JSON.stringify(body));

createServer((req, res) => {
  const url = new URL(req.url, 'http://kakao');
  if (url.pathname === '/token') {
    let body = '';
    req.on('data', (d) => (body += d)).on('end', () =>
      json(res, { access_token: new URLSearchParams(body).get('code'), token_type: 'bearer', expires_in: 3600 }));
  } else if (url.pathname === '/me') {
    const id = Number(req.headers.authorization?.split(' ')[1]);
    if (id > 0) json(res, { id });
    else res.writeHead(401).end();
  } else if (url.pathname === '/authorize') {
    // 브라우저가 여는 로그인 화면 대신 (infra/e2e). 묻지 않고 1번 사람으로 돌려보낸다
    const back = new URL(url.searchParams.get('redirect_uri'));
    back.searchParams.set('code', '1');
    back.searchParams.set('state', url.searchParams.get('state'));
    res.writeHead(302, { location: back.href }).end();
  } else res.writeHead(404).end();
}).listen(8000);
