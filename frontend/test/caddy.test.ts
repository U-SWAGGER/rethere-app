import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { test } from 'node:test';

const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');

/** 화면의 주소 전부. ":tripId" 자리에는 1을 넣는다 */
function screens() {
  const found: string[] = [];
  let parent = '';
  for (const [, path] of read('../src/router.tsx').matchAll(/path: '([^']+)'/g)) {
    if (path === '*') continue;
    if (path.startsWith('/')) parent = path;
    found.push((path.startsWith('/') ? path : `${parent}/${path}`).replace(/:\w+/g, '1'));
  }
  return found;
}

/** Caddyfile에서 이름이 붙은 path 조건에 맞는지 본다 */
function matcher(name: string) {
  const line = read('../Caddyfile').match(new RegExp(`@${name} path (.+)`))![1].trim();
  const rules = line.split(' ').map((p) => new RegExp(`^${p.replaceAll('.', '\\.').replaceAll('*', '.*')}$`));
  return (path: string) => rules.some((r) => r.test(path));
}

const pages = new RegExp(read('../Caddyfile').match(/@pages path_regexp (.+)/)![1].trim());

test('router.tsx의 주소는 Caddyfile에도 있다. 없으면 404가 된다', () => {
  const known = matcher('screens');
  assert.ok(screens().length > 25);
  assert.deepEqual(screens().filter((p) => !known(p) && !pages.test(p)), []);
});

test('나만 보거나 링크로만 보는 화면은 검색엔진에 나오지 않는다', () => {
  const hidden = matcher('private');
  const open = ['/', '/works', '/works/1', '/places/1', '/map', '/search', '/rule', '/request', '/terms', '/privacy', '/help'];
  assert.deepEqual(screens().filter((p) => !hidden(p)).sort(), open.sort());
});

/** 접속 기록에 적히는 주소의 종류. Caddyfile의 {log_route}와 같은 순서로 본다 */
function logged(path: string) {
  const block = read('../Caddyfile').match(/\{log_route\} \{\n([\s\S]*?)\n\t\}/)![1];
  for (const line of block.split('\n')) {
    const [input, output] = line.trim().split(' ');
    if (input === 'default') return output;
    const found = input.startsWith('~') ? path.match(new RegExp(input.slice(1))) : path === input && [path];
    if (found) return output.replace('${1}', found[1]);
  }
}

test('화면과 API의 주소는 접속 기록에 종류로 남는다. 빠지면 unmatched가 된다', () => {
  const java = new URL('../../backend/src/main/java/', import.meta.url);
  const apis = readdirSync(java, { recursive: true, encoding: 'utf8' })
    .filter((f) => f.endsWith('.java'))
    .flatMap((f) => [...readFileSync(new URL(f.replaceAll('\\', '/'), java), 'utf8').matchAll(/"(\/api\/[a-z]+)/g)].map((m) => m[1]));
  assert.ok(new Set(apis).size > 15);
  assert.deepEqual([...new Set([...screens(), ...apis])].filter((p) => logged(p) === 'unmatched'), []);
});

test('접속 기록에는 주소에 든 열쇠가 남지 않는다', () => {
  for (const path of ['/shared/', '/invites/', '/logs/', '/api/shared/', '/api/invites/', '/api/logs/', '/api/login/callback/', '/', '/api/', '/Shared/', '/sharedX'])
    assert.ok(!logged(`${path}SECRET`)!.includes('SECRET'), path);
});
