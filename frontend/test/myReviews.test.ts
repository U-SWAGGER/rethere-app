import assert from 'node:assert/strict';
import { test } from 'node:test';
import { byMonth, worksOf } from '../src/entities/review/model/myReviews.ts';

test('다녀온 곳: 달마다 묶고 해가 다르면 나눈다', () => {
  const list = ['2027-01-02', '2026-12-31', '2026-12-01', '2026-01-05'].map((visitedOn) => ({ visitedOn }));
  assert.deepEqual(
    byMonth(list).map((g) => [g.month, g.items.length]),
    [['2027년 1월', 1], ['2026년 12월', 2], ['2026년 1월', 1]],
  );
});

test('다녀온 곳: 작품은 한 번씩만 가나다순이다', () => {
  const a = { id: 1, title: '하나' };
  const b = { id: 2, title: '가나' };
  assert.deepEqual(worksOf([{ works: [a, b] }, { works: [{ ...a }] }, { works: [] }]), [b, a]);
});
