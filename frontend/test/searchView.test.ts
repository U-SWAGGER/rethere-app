import assert from 'node:assert/strict';
import { test } from 'node:test';
import type { SearchResult } from '../src/shared/api/index.ts';
import { readTab, tabs } from '../src/pages/search/model/searchView.ts';

test('찾기: 나눠 보기 단추의 수는 찾은 수이고, 전체는 둘을 더한다', () => {
  const found = { works: [{}, {}], places: [{}, {}, {}] } as SearchResult;
  assert.deepEqual(
    tabs(found).map((t) => t.label),
    ['전체 5', '작품 2', '장소 3'],
  );
});

test('찾기: 주소에 모르는 칸이 있으면 전체로 본다', () => {
  assert.equal(readTab('places'), 'places');
  assert.equal(readTab('없는 칸'), '');
  assert.equal(readTab(null), '');
});
