import assert from 'node:assert/strict';
import { test } from 'node:test';
import { aimAt, FRAME, far, front, near, sceneAt } from '../src/pages/home/model/filmPath.ts';

test('필름의 길은 조각끼리 끊기지 않고 거리가 늘기만 한다', () => {
  for (const path of [front, near, far])
    path.forEach(([x, y, , , s, nextX, nextY, nextS], i) => {
      assert.ok(nextS > s);
      if (i) assert.deepEqual([x, y, s].map((n) => n.toFixed(6)), path[i - 1].slice(5).map((n) => n.toFixed(6)));
      assert.ok(Number.isFinite(nextX + nextY));
    });
});

test('필름을 한 장면 넘기면 번호도 하나 바뀌고, 끝에서는 처음으로 이어진다', () => {
  for (const count of [1, 3, 5])
    for (const off of [0, 100, 479, -700, 9999]) {
      const now = sceneAt(aimAt(off, 0), count);
      assert.equal(sceneAt(aimAt(off, 1), count), (now + 1) % count);
      assert.equal(sceneAt(aimAt(off, -1), count), (now + count - 1) % count);
    }
});

test('필름을 단추로 넘기면 장면 하나의 폭만큼만 더 간다', () => {
  assert.ok(Math.abs(aimAt(0, 1) - aimAt(0, 0) - FRAME) < 1e-9);
});
