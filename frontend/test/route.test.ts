import assert from 'node:assert/strict';
import { test } from 'node:test';
import type { TripPlace } from '../src/api.ts';
import { canShare } from '../src/route.ts';

const place = (more: Partial<TripPlace>): TripPlace => ({
  id: 1,
  day: 1,
  date: '2027-01-14',
  time: null,
  kind: 'PLACE',
  hidden: false,
  placeId: 1,
  name: '지어낸 장소',
  visitState: 'OPEN',
  access: '자유',
  latitude: 37,
  longitude: 127,
  memo: null,
  ...more,
});

test('보내는 글에는 갈 수 있는 촬영지만 넣는다', () => {
  assert.equal(canShare(place({})), true);
  // 위치를 공개하지 않는 곳은 이름만 들어간다
  assert.equal(canShare(place({ latitude: null, longitude: null, visitState: 'BLOCKED' })), true);
  // 숙소를 단톡방에 알리지 않는다
  for (const kind of ['LODGING', 'MEAL', 'ETC'] as const) assert.equal(canShare(place({ kind, visitState: null })), false);
  assert.equal(canShare(place({ hidden: true, name: null })), false);
  assert.equal(canShare(place({ visitState: 'GONE' })), false);
});
