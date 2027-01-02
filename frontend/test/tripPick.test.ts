import assert from 'node:assert/strict';
import { test } from 'node:test';
import { blockedReason, findMade, needsAsk } from '../src/pages/work/model/tripPick.ts';

const place = { visitState: 'WAITING' as const, access: '모름' as const, locationOpen: true };

test('여행 만들기: 없어진 곳, 방문 불가, 위치를 공개하지 않는 곳은 담을 수 없다', () => {
  assert.equal(blockedReason(place), undefined);
  assert.ok(blockedReason({ ...place, visitState: 'GONE' }));
  assert.ok(blockedReason({ ...place, visitState: 'BLOCKED', access: '불가' }));
  assert.ok(blockedReason({ ...place, locationOpen: false }));
});

test('여행 만들기: 사유지와 통제는 담을 수 있지만 먼저 묻는다', () => {
  assert.equal(needsAsk({ ...place, visitState: 'BLOCKED', access: '사유지' }), true);
  assert.equal(needsAsk({ ...place, visitState: 'BLOCKED', access: '통제' }), true);
  assert.equal(needsAsk({ ...place, visitState: 'BLOCKED', access: '불가' }), false);
  assert.equal(needsAsk(place), false);
});

test('여행 만들기: 답을 받지 못했으면 이름과 날짜가 같은 빈 여행을 이어서 쓴다', () => {
  const trip = { id: 3, title: '지어낸 여행', startDate: '2027-02-01', endDate: '2027-02-01', owner: true, placeCount: 0 };
  const form = { title: ' 지어낸 여행 ', start: '2027-02-01', end: '' };
  assert.equal(findMade([trip], form)?.id, 3);
  assert.equal(findMade([{ ...trip, placeCount: 2 }], form), undefined);
  assert.equal(findMade([{ ...trip, owner: false }], form), undefined);
  assert.equal(findMade([trip], { ...form, end: '2027-02-02' }), undefined);
});
