import assert from 'node:assert/strict';
import { test } from 'node:test';
import { withTag } from '../src/shared/lib/withTag.ts';

test('닉네임 뒤에 태그를 붙인다', () => {
  assert.equal(withTag('민지', 'K7M2QX'), '민지 #K7M2QX');
});

test('태그가 없는 사람은 이름만 나온다', () => {
  assert.equal(withTag('이름만'), '이름만');
});
