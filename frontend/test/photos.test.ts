import assert from 'node:assert/strict';
import { test } from 'node:test';
import { fit } from '../src/pages/review/model/photos.ts';

test('사진: 긴 쪽을 1600에 맞추고 작은 사진은 그대로 둔다', () => {
  assert.deepEqual(fit(4000, 3000), [1600, 1200]);
  assert.deepEqual(fit(3000, 4000), [1200, 1600]);
  assert.deepEqual(fit(800, 600), [800, 600]);
  assert.deepEqual(fit(20000, 2), [1600, 1]);
});
