import assert from 'node:assert/strict';
import { test } from 'node:test';
import { filterQuery, pageNumbers, readFilter } from '../src/pages/works/model/workFilter.ts';

const read = (query: string) => readFilter(new URLSearchParams(query));

test('고른 조건은 주소에 적었다가 그대로 읽는다', () => {
  const filter = { q: '지어낸 작품&a=1', type: '영화', decade: '1990', sort: 'old', page: 3 };
  assert.deepEqual(read(filterQuery(filter)), filter);
});

test('조건이 없으면 주소에 아무것도 적지 않는다', () => {
  assert.equal(filterQuery(read('')), '');
  assert.equal(filterQuery({ ...read(''), q: '  ' }), '');
});

test('잘못된 값은 고르지 않은 것으로 본다', () => {
  assert.deepEqual(read('type=예능&decade=1985&sort=x&page=-1'), read(''));
  for (const page of ['0', '1.5', 'a', '99999']) assert.equal(read(`page=${page}`).page, 1);
});

test('쪽 번호는 처음, 끝, 지금의 앞뒤만 보여준다', () => {
  assert.deepEqual(pageNumbers(1, 1), [1]);
  assert.deepEqual(pageNumbers(1, 2), [1, 2]);
  assert.deepEqual(pageNumbers(3, 5), [1, 2, 3, 4, 5]);
  assert.deepEqual(pageNumbers(4, 7), [1, 2, 3, 4, 5, 6, 7]);
  assert.deepEqual(pageNumbers(5, 30), [1, null, 4, 5, 6, null, 30]);
  assert.deepEqual(pageNumbers(30, 30), [1, null, 29, 30]);
});
