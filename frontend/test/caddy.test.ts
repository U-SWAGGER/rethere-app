import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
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
