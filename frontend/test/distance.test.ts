import assert from 'node:assert/strict';
import { test } from 'node:test';
import { distanceText, nearMe } from '../src/shared/lib/distance.ts';

test('거리를 읽기 쉽게 바꾼다', () => {
  assert.equal(distanceText(0), '10m');
  assert.equal(distanceText(847), '850m');
  assert.equal(distanceText(996), '1.0km');
  assert.equal(distanceText(1240), '1.2km');
  assert.equal(distanceText(9960), '10km');
  assert.equal(distanceText(24400), '24km');
});

// 모두 지어낸 자리다. 위도 0.001도는 약 111m다
const here = { latitude: 10, longitude: 20 };
const at = (id: number, latitude: number | null, longitude: number | null) => ({ id, latitude, longitude });

test('1km 안에 있는 곳만 가까운 순서로 준다', () => {
  const found = nearMe([at(1, 10.008, 20), at(2, 10.0091, 20), at(3, 10, 20.002), at(4, 10, 20)], here);
  assert.deepEqual(found.map((p) => p.id), [4, 3, 1]);
  assert.equal(found[0].meters, 0);
  assert.equal(Math.round(found[2].meters), 890);
});

test('좌표가 없는 곳은 내 주변에 나오지 않는다', () => {
  assert.deepEqual(nearMe([at(1, null, null), at(2, 10, null), at(3, null, 20)], here), []);
});
