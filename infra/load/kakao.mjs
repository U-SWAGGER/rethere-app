// 가짜 카카오. 부하 테스트의 네트워크 안에만 있다. 로그인할 사람의 번호를 code에 적어 보내면 그 번호를 돌려준다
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
  } else res.writeHead(404).end();
}).listen(8000);
