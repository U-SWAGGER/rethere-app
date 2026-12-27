import assert from 'node:assert/strict';
import { test } from 'node:test';
import { distanceText } from '../src/distance.ts';

test('거리를 읽기 쉽게 바꾼다', () => {
  assert.equal(distanceText(0), '10m');
  assert.equal(distanceText(847), '850m');
  assert.equal(distanceText(996), '1.0km');
  assert.equal(distanceText(1240), '1.2km');
  assert.equal(distanceText(9960), '10km');
  assert.equal(distanceText(24400), '24km');
});
