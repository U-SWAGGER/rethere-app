import assert from 'node:assert/strict';
import { test } from 'node:test';
import { cleanCode, codeError } from '../src/pages/friends/model/friendCode.ts';

test('친구 코드: 빈칸을 빼고 대문자로 바꾼 뒤 여덟 자리로 자른다', () => {
  assert.equal(cleanCode(' abcd 2345 '), 'ABCD2345');
  assert.equal(cleanCode('abcd2345xyz'), 'ABCD2345');
});

test('친구 코드: 모자라거나 내 코드면 까닭을 알린다', () => {
  assert.match(codeError('ABCD', 'ZZZZ2222')!, /여덟 자리/);
  assert.match(codeError('ZZZZ2222', 'ZZZZ2222')!, /내 코드/);
  assert.equal(codeError('ABCD2345', 'ZZZZ2222'), undefined);
});
