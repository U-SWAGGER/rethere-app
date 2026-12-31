import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { SCREENS, screenOf } from '../src/shared/config/screens.ts';

const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');

test('주소를 화면의 종류로 바꾼다. 번호와 키는 남지 않는다', () => {
  assert.equal(screenOf('/'), 'HOME');
  assert.equal(screenOf('/works/7'), 'WORK');
  assert.equal(screenOf('/places/7/review'), 'REVIEW');
  assert.equal(screenOf('/trips/new'), 'TRIP_FORM');
  assert.equal(screenOf('/trips/7'), 'TRIP');
  assert.equal(screenOf('/logs/made-up-key'), 'TRIP_LOG');
});

test('router.tsx의 화면은 모두 세거나, 세지 않는 것으로 적혀 있다', () => {
  let parent = '';
  const skipped: string[] = [];
  for (const [, path] of read('../src/router.tsx').matchAll(/path: '([^']+)'/g)) {
    if (path === '*') continue;
    if (path.startsWith('/')) parent = path;
    const full = path.startsWith('/') ? path : `${parent}/${path}`;
    if (!full.startsWith('/admin') && !screenOf(full.replace(/:\w+/g, '1'))) skipped.push(full);
  }
  assert.deepEqual(skipped.sort(), ['/join', '/login/done', '/privacy', '/terms']);
});

test('화면의 이름은 서버의 Screen.java와 같다', () => {
  const java = read('../../backend/src/main/java/com/rethere/user/Screen.java').match(/enum Screen \{([^}]+)\}/)![1];
  assert.deepEqual(java.split(',').map((name) => name.trim()), Object.keys(SCREENS));
});
