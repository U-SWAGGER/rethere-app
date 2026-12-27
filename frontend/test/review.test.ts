import assert from 'node:assert/strict';
import { test } from 'node:test';
import { koreaToday } from '../src/dates.ts';
import { missing, worksToShow } from '../src/review.ts';

const works = ['하나', '둘', '셋', '넷', '다섯', '여섯 번째', '일곱'].map((title, i) => ({ id: i + 1, title }));
const ids = (picked: number[], q: string) => worksToShow(works, picked, q).map((w) => w.id);

test('작품 고르기: 처음에 5편, 나머지는 찾아야 나오고 고른 것은 늘 보인다', () => {
  assert.deepEqual(ids([], ''), [1, 2, 3, 4, 5]);
  assert.deepEqual(ids([7], ' '), [1, 2, 3, 4, 5, 7]);
  assert.deepEqual(ids([1], '여섯번'), [1, 6]);
  assert.deepEqual(ids([], '없는 작품'), []);
});

test('리뷰: 꼭 고르는 것이 빠지면 이름을 알려준다', () => {
  const draft = { visitedOn: '2027-01-14', workIds: [1], noWork: false, rating: 4, status: 'SAME', statusNote: '' } as const;
  const check = (change: object) => missing({ ...draft, workIds: [1], ...change }, '2027-01-14');
  assert.deepEqual(check({}), []);
  assert.deepEqual(check({ visitedOn: '2027-01-15' }), ['다녀온 날짜']);
  assert.deepEqual(check({ workIds: [], noWork: true }), []);
  assert.deepEqual(check({ status: 'OTHER', statusNote: ' ' }), ['기타에 적을 한 줄']);
  assert.deepEqual(check({ visitedOn: '', workIds: [], rating: 0, status: '' }), [
    '다녀온 날짜', '보고 온 작품', '만족도', '지금 모습',
  ]);
});

test('오늘은 한국 날짜다', () => {
  assert.equal(koreaToday(new Date('2027-01-13T14:59:00Z')), '2027-01-13');
  assert.equal(koreaToday(new Date('2027-01-13T15:00:00Z')), '2027-01-14');
});
