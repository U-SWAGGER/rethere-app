import assert from 'node:assert/strict';
import { test } from 'node:test';
import { apiQuery, pageQuery, readPlaceFilter } from '../src/entities/place/lib/placeFilter.ts';

const read = (query: string) => readPlaceFilter(new URLSearchParams(query));

test('고른 조건은 주소에 적었다가 그대로 읽는다', () => {
  const filter = { q: '지어낸 곳&a', region: '서울', state: 'CLOSED', work: '7' };
  assert.deepEqual(read(pageQuery(filter)), filter);
  assert.equal(new URLSearchParams(apiQuery(filter)).get('workId'), '7');
});

test('조건이 없거나 잘못되면 비어 있다', () => {
  assert.equal(pageQuery(read('')), '');
  assert.equal(pageQuery(read('state=GONE&work=a&q=%20')), '');
});
