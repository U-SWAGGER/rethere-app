import assert from 'node:assert/strict';
import { test } from 'node:test';
import { lotLink, mapLinks, openApp, parkingSearch, phoneOf } from '../src/entities/place/lib/mapLinks.ts';

// 지어낸 장소다
const place = { name: '가짜 역, 앞', address: '지어낸시 1', addressOld: false, latitude: 10.5, longitude: 20.25 };
const hrefs = (p = {}) => mapLinks({ ...place, ...p }).map((m) => decodeURIComponent(m.href));

test('길찾기: 카카오는 좌표로, 네이버와 구글은 주소로 연다', () => {
  assert.deepEqual(hrefs(), [
    'https://map.kakao.com/link/to/가짜 역  앞,10.5,20.25',
    'https://map.naver.com/p/search/지어낸시 1',
    'https://www.google.com/maps/dir/?api=1&destination=지어낸시 1',
  ]);
});

test('길찾기: 주소가 없거나 옛 이름이면 구글은 좌표로 연다', () => {
  for (const p of [{ address: null }, { addressOld: true }])
    assert.equal(hrefs(p)[2], 'https://www.google.com/maps/dir/?api=1&destination=10.5,20.25');
});

test('길찾기: 좌표가 없거나 주소가 옛 이름이면 이름으로 찾는다', () => {
  assert.deepEqual(hrefs({ latitude: null, longitude: null, addressOld: true }), [
    'https://map.kakao.com/link/search/가짜 역, 앞',
    'https://map.naver.com/p/search/가짜 역, 앞',
    'https://www.google.com/maps/dir/?api=1&destination=가짜 역, 앞',
  ]);
});

test('길찾기: 이름의 특수 문자가 주소를 바꾸지 않는다', () => {
  for (const m of mapLinks({ ...place, name: 'a&b/c?d#e', address: null, latitude: null, longitude: null }))
    assert.ok(m.href.endsWith('a%26b%2Fc%3Fd%23e'), m.href);
});

const SITE = 'https://rethere.example';
const SEARCH = 'https://map.naver.com/p/search/%EC%A7%80%EC%96%B4%EB%82%B8%EC%8B%9C%201';

test('길찾기: 휴대폰은 네이버 지도 앱의 길찾기를 열고 출발지는 비운다', () => {
  const ios = mapLinks(place, 'ios', SITE);
  const url = new URL(ios[1]!.href);
  assert.equal(url.protocol + '//' + url.host + url.pathname, 'nmap://route/public');
  assert.deepEqual(Object.fromEntries(url.searchParams), {
    dlat: '10.5',
    dlng: '20.25',
    dname: '가짜 역, 앞',
    appname: SITE,
  });
  assert.equal(ios[1]!.fallback, SEARCH);

  const [route, intent] = mapLinks(place, 'android', SITE)[1]!.href.split('#Intent;');
  assert.equal(route, ios[1]!.href.replace('nmap:', 'intent:'));
  assert.deepEqual(intent!.split(';'), [
    'scheme=nmap',
    'action=android.intent.action.VIEW',
    'category=android.intent.category.BROWSABLE',
    'package=com.nhn.android.nmap',
    `S.browser_fallback_url=${encodeURIComponent(SEARCH)}`,
    'end',
  ]);
  // 카카오맵과 구글 지도는 PC와 같다
  for (const i of [0, 2]) assert.deepEqual(ios[i], mapLinks(place)[i]);
});

test('길찾기: 이름의 특수 문자가 앱의 주소를 바꾸지 않는다', () => {
  const href = mapLinks({ ...place, name: 'a&b;c#d' }, 'android', SITE)[1]!.href;
  assert.ok(href.includes('dname=a%26b%3Bc%23d&appname='), href);
});

test('길찾기: 좌표가 없으면 휴대폰에서도 찾기 화면을 연다', () => {
  for (const phone of ['android', 'ios'] as const)
    assert.deepEqual(mapLinks({ ...place, latitude: null, longitude: null }, phone, SITE)[1], {
      label: '네이버 지도',
      href: SEARCH,
    });
});

test('휴대폰인지 브라우저 이름으로 안다', () => {
  assert.equal(phoneOf('Mozilla/5.0 (Linux; Android 16; Pixel 9) Chrome/143.0 Mobile Safari/537.36'), 'android');
  assert.equal(phoneOf('Mozilla/5.0 (iPhone; CPU iPhone OS 19_0 like Mac OS X) Safari/604.1'), 'ios');
  assert.equal(phoneOf('Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/143.0 Safari/537.36'), undefined);
  assert.equal(phoneOf('Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Safari/605.1.15'), undefined);
});

test('아이폰: 앱이 열리면 그대로 두고, 열리지 않으면 찾기 화면으로 보낸다', (t) => {
  t.mock.timers.enable({ apis: ['setTimeout'] });
  const doc = Object.assign(new EventTarget(), { hidden: false });
  const win = Object.assign(new EventTarget(), { location: { href: '' } });
  Object.assign(globalThis, { document: doc, window: win });
  t.after(() => {
    for (const key of ['document', 'window']) Reflect.deleteProperty(globalThis, key);
  });

  openApp('nmap://a', SEARCH);
  assert.equal(win.location.href, 'nmap://a');
  t.mock.timers.tick(2_000);
  assert.equal(win.location.href, SEARCH);

  openApp('nmap://a', SEARCH);
  doc.hidden = true;
  doc.dispatchEvent(new Event('visibilitychange'));
  t.mock.timers.tick(10_000);
  assert.equal(win.location.href, 'nmap://a');
});

test('주차장: 카카오맵은 좌표로 열고, 없으면 네이버 지도에서 장소 이름으로 찾는다', () => {
  assert.equal(
    decodeURIComponent(lotLink({ name: '가짜, 주차장', latitude: 10.5, longitude: 20.25 })),
    'https://map.kakao.com/link/map/가짜  주차장,10.5,20.25',
  );
  assert.equal(decodeURIComponent(parkingSearch('가짜 역')), 'https://map.naver.com/p/search/가짜 역 주차장');
  assert.ok(parkingSearch('a/b?c').includes('a%2Fb%3Fc%20'));
});
