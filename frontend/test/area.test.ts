import assert from 'node:assert/strict';
import { test } from 'node:test';
import { area } from '../src/entities/place/lib/area.ts';

test('주소를 시와 구까지 줄인다', () => {
  assert.equal(area('지어낸시 가짜구 없는로 1'), '지어낸시 가짜구');
  assert.equal(area('  지어낸시   가짜구  '), '지어낸시 가짜구');
  assert.equal(area('지어낸시'), '지어낸시');
});

test('주소가 없으면 아무것도 쓰지 않는다', () => {
  assert.equal(area(null), undefined);
  assert.equal(area('   '), undefined);
});
