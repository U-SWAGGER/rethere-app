import assert from 'node:assert/strict';
import { test } from 'node:test';
import { lotLink, mapLinks, parkingSearch } from '../src/mapLinks.ts';

// 지어낸 장소다
const place = { name: '가짜 역, 앞', address: '지어낸시 1', addressOld: false, latitude: 10.5, longitude: 20.25 };
const hrefs = (p = {}) => mapLinks({ ...place, ...p }).map((m) => decodeURIComponent(m.href));

test('길찾기: 카카오와 구글은 좌표로, 네이버는 주소로 연다', () => {
  assert.deepEqual(hrefs(), [
    'https://map.kakao.com/link/to/가짜 역  앞,10.5,20.25',
    'https://map.naver.com/p/search/지어낸시 1',
    'https://www.google.com/maps/dir/?api=1&destination=10.5,20.25',
  ]);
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

test('주차장: 카카오맵은 좌표로 열고, 없으면 네이버 지도에서 장소 이름으로 찾는다', () => {
  assert.equal(
    decodeURIComponent(lotLink({ name: '가짜, 주차장', latitude: 10.5, longitude: 20.25 })),
    'https://map.kakao.com/link/map/가짜  주차장,10.5,20.25',
  );
  assert.equal(decodeURIComponent(parkingSearch('가짜 역')), 'https://map.naver.com/p/search/가짜 역 주차장');
  assert.ok(parkingSearch('a/b?c').includes('a%2Fb%3Fc%20'));
});
