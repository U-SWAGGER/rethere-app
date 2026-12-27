import assert from 'node:assert/strict';
import { test } from 'node:test';
import type { PlaceItem, WorkItem } from '../src/api.ts';
import { pickPlaces, pickWorks, whichHome } from '../src/homePicks.ts';

const work = (id: number): WorkItem => ({ id, title: `지어낸 작품 ${id}`, type: '드라마', year: 2001, placeCount: 10 - id });
const place = (placeId: number, visitState: PlaceItem['visitState'], address: string | null = '지어낸시 가짜구'): PlaceItem => ({
  placeId,
  name: `꾸며낸 장소 ${placeId}`,
  address,
  latitude: null,
  longitude: null,
  visitState,
  access: '모름',
  lastCheckedOn: null,
  works: [{ id: 1, title: '지어낸 작품 1' }],
  workCount: 1,
});

test('로그인 전에는 랜딩, 가입한 사람에게는 홈을 보여준다', () => {
  assert.equal(whichHome(undefined), 'wait');
  assert.equal(whichHome(null), 'landing');
  assert.equal(whichHome({ joined: false }), 'landing');
  assert.equal(whichHome({ joined: true }), 'home');
});

test('작품은 받은 순서대로 앞에서 고른다', () => {
  assert.deepEqual(pickWorks([work(1), work(2), work(3)], 2).map((w) => w.id), [1, 2]);
  assert.deepEqual(pickWorks([], 4), []);
});

test('장소는 주소가 있는 곳만, 방문 가능한 곳을 먼저 고른다', () => {
  const picked = pickPlaces([place(1, 'WAITING'), place(2, 'OPEN', null), place(3, 'GONE'), place(4, 'OPEN')], 3);
  assert.deepEqual(picked.map((p) => p.placeId), [4, 1, 3]);
});
