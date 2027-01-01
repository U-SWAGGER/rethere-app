import assert from 'node:assert/strict';
import { test } from 'node:test';
import { countOf, hasPin, regionOptions } from '../src/pages/map/model/mapList.ts';

const list = { items: [], counts: { OPEN: 2, WAITING: 3, CLOSED: 1 }, regions: ['가짜도'], work: null };

test('상태마다의 수를 붙이고, 전체는 모두 더한다', () => {
  assert.equal(countOf(list, false, ''), ' 6');
  assert.equal(countOf(list, false, 'WAITING'), ' 3');
});

test('아직 받지 않았거나 내 주변을 보면 수를 붙이지 않는다', () => {
  assert.equal(countOf(undefined, false, ''), '');
  assert.equal(countOf(list, true, 'OPEN'), '');
});

test('주소에 적힌 지역이 목록에 없어도 고를 수 있다', () => {
  const values = (picked: string) => regionOptions(list.regions, picked).map((o) => o.value);
  assert.deepEqual(values(''), ['', '가짜도']);
  assert.deepEqual(values('가짜도'), ['', '가짜도']);
  assert.deepEqual(values('없는도'), ['', '가짜도', '없는도']);
});

test('위치를 공개하지 않는 곳은 핀이 없다', () => {
  const place = {
    placeId: 1, name: '지어낸 곳', address: null, visitState: 'WAITING' as const, access: '모름' as const,
    lastCheckedOn: null, works: [], workCount: 0,
  };
  assert.equal(hasPin({ ...place, latitude: null, longitude: null }), false);
  assert.equal(hasPin({ ...place, latitude: 0, longitude: 0 }), true);
});
