import assert from 'node:assert/strict';
import { test } from 'node:test';
import { groupPins } from '../src/groupPins.ts';

// 지어낸 바다 위의 자리다
const pin = (placeId: number, latitude: number, longitude: number) => ({ placeId, latitude, longitude });
const ids = (zoom: number, selected?: number) =>
  groupPins([pin(1, 1, 1), pin(2, 1.001, 1.001), pin(3, 1, 9)], zoom, selected).map((g) => g.map((p) => p.placeId));

test('멀리서 보면 묶고 가까이 보면 푼다', () => {
  assert.deepEqual(ids(7), [[1, 2], [3]]);
  assert.deepEqual(ids(18), [[1], [2], [3]]);
});

test('고른 장소는 묶지 않는다', () => {
  assert.deepEqual(ids(7, 1), [[2], [3], [1]]);
});

test('같은 자리는 끝까지 확대해도 묶여 있다', () => {
  assert.equal(groupPins([pin(1, 1, 1), pin(2, 1, 1)], 21).length, 1);
});
