import assert from 'node:assert/strict';
import { test } from 'node:test';
import { pickPlaces, pinsOf, stateChips } from '../src/pages/work/model/placeGroups.ts';
import type { VisitState } from '../src/shared/api/dto/place.ts';
import type { WorkPlace } from '../src/shared/api/dto/work.ts';

const place = (id: number, visitState: VisitState, spot: number | null = 37): WorkPlace => ({
  id,
  name: `지어낸 곳 ${id}`,
  address: null,
  latitude: spot,
  longitude: spot === null ? null : 127,
  visitState,
  access: '모름',
  lastCheckedOn: null,
  locationOpen: spot !== null,
  check: null,
  scenes: [],
});
const places = [place(1, 'WAITING'), place(2, 'OPEN'), place(3, 'GONE'), place(4, 'BLOCKED', null), place(5, 'WAITING')];

test('상태별 수를 더하면 전체의 수다. 없어진 곳은 갈 수 없는 곳에 넣는다', () => {
  assert.deepEqual(
    stateChips(places).map((c) => c.label),
    ['전체 5', '지금 갈 수 있는 곳 1', '확인 중 2', '갈 수 없는 곳 2'],
  );
});

test('고른 상태만 남기고 순서는 바꾸지 않는다', () => {
  const ids = (picked: Parameters<typeof pickPlaces>[1]) => pickPlaces(places, picked).map((p) => p.id);
  assert.deepEqual(ids(''), [1, 2, 3, 4, 5]);
  assert.deepEqual(ids('waiting'), [1, 5]);
  assert.deepEqual(ids('closed'), [3, 4]);
  assert.deepEqual(pickPlaces([], 'open'), []);
});

test('위치를 공개하지 않는 곳은 지도에 찍지 않는다', () => {
  assert.deepEqual(pinsOf(places).map((p) => p.placeId), [1, 2, 3, 5]);
});
