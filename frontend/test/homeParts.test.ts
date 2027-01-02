import assert from 'node:assert/strict';
import { test } from 'node:test';
import { nearArea } from '../src/pages/home/model/nearArea.ts';
import { pickRecent } from '../src/pages/home/model/recent.ts';
import type { Recent } from '../src/pages/home/model/recent.ts';

test('홈: 카드의 주소는 시와 군부터 적는다', () => {
  assert.equal(nearArea('강원특별자치도 가짜시 지어낸읍 해안로 1'), '가짜시 지어낸읍');
  assert.equal(nearArea('인천광역시 가짜구 꾸민로 2'), '인천 가짜구');
  assert.equal(nearArea('경기도 가짜시 꾸민로 3'), '가짜시');
  assert.equal(nearArea(null), '');
});

test('홈: 최근 기록은 장소와 상관없이 방문한 날이 늦은 것부터다', () => {
  const review = (id: number, visitedOn: string) => ({ id, visitedOn }) as Recent['review'];
  const got = [
    { place: { id: 1, name: '가' }, items: [review(1, '2026-12-01'), review(2, '2026-11-01')] },
    { place: { id: 2, name: '나' }, items: [review(3, '2026-12-20'), review(4, '2026-12-01')] },
  ];
  assert.deepEqual(pickRecent(got, 3).map((r) => r.review.id), [3, 4, 1]);
  assert.deepEqual(pickRecent([], 3), []);
});
