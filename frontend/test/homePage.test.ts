import assert from 'node:assert/strict';
import { test } from 'node:test';
import type { WorkDetail, WorkItem, WorkPlace } from '../src/shared/api/index.ts';
import { PINNED_PLACES, PINNED_WORK, pickPlaces, pickWorks, whichHome } from '../src/pages/home/model/homePicks.ts';

const work = (id: number): WorkItem => ({ id, title: `지어낸 작품 ${id}`, type: '드라마', year: 2001, placeCount: 3 });
const place = (id: number, visitState: WorkPlace['visitState'] = 'WAITING', address: string | null = '지어낸시 가짜구') =>
  ({ id, name: `꾸며낸 장소 ${id}`, address, visitState }) as WorkPlace;
const pinned = { ...work(PINNED_WORK), places: [place(2)] } as unknown as WorkDetail;
const ids = (list: { id: number }[]) => list.map((x) => x.id);

test('홈: 로그인 전과 가입을 끝내지 않은 사람은 랜딩, 가입한 사람은 홈이다', () => {
  assert.equal(whichHome(undefined), 'wait');
  assert.equal(whichHome(null), 'landing');
  assert.equal(whichHome({ joined: false }), 'landing');
  assert.equal(whichHome({ joined: true }), 'home');
});

test('홈: 고정한 작품은 받은 순서와 상관없이 맨 앞이고 한 번만 나온다', () => {
  assert.deepEqual(ids(pickWorks([work(7), work(8), work(PINNED_WORK)], pinned, 2)), [PINNED_WORK, 7]);
  assert.deepEqual(ids(pickWorks([work(7), work(PINNED_WORK), work(8)], undefined, 4)), [PINNED_WORK, 7, 8]);
});

test('홈: 고정한 작품이 목록에 없으면 따로 받은 것을 앞에 둔다', () => {
  const [first, second] = pickWorks([work(7)], pinned, 4);
  assert.deepEqual([first.id, first.placeCount, second.id], [PINNED_WORK, 1, 7]);
  assert.deepEqual(ids(pickWorks([work(7)], undefined, 4)), [7]);
  assert.deepEqual(pickWorks([], undefined, 4), []);
});

test('홈: 고정한 장소는 받은 순서와 출입 상태가 바뀌어도 정한 순서로 나온다', () => {
  const states = ['OPEN', 'GONE', 'BLOCKED', 'WAITING'] as const;
  const got = [place(900, 'OPEN'), ...[...PINNED_PLACES].reverse().map((id, i) => place(id, states[i])), place(901, 'OPEN')];
  assert.deepEqual(ids(pickPlaces(got, 4)), PINNED_PLACES);
});

test('홈: 받지 못한 고정 장소는 주소가 있는 다른 곳으로 채우고, 방문 가능한 곳이 먼저다', () => {
  const got = [place(900), place(901, 'OPEN', null), place(902, 'OPEN'), place(PINNED_PLACES[0])];
  assert.deepEqual(ids(pickPlaces(got, 4)), [PINNED_PLACES[0], 902, 900]);
  assert.deepEqual(pickPlaces([], 4), []);
});
