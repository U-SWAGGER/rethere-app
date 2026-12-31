import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { groupPins } from '../src/widgets/place-map/lib/groupPins.ts';

// 지어낸 바다 위의 자리다
const pin = (placeId: number, latitude: number, longitude: number) => ({ placeId, latitude, longitude });
const ids = (zoom: number, selected?: number) =>
  groupPins([pin(1, 1, 1), pin(2, 1.001, 1.001), pin(3, 1, 9)], zoom, selected).map((g) => g.map((p) => p.placeId));

test('멀리서 보면 묶고 가까이 보면 푼다', () => {
  assert.deepEqual(ids(7), [[1, 2], [3]]);
  assert.deepEqual(ids(18), [[1], [2], [3]]);
});

test('고른 장소는 묶지 않는다', () => {
  assert.deepEqual(ids(7, 1), [[2], [3], [1]]);
});

test('같은 자리는 끝까지 확대해도 묶여 있다', () => {
  assert.equal(groupPins([pin(1, 1, 1), pin(2, 1, 1)], 21).length, 1);
});

/** 화면에서 묶음이 찍히는 자리. GroupedPins와 같이 묶인 곳의 가운데다 */
function center(pins: { latitude: number; longitude: number }[], zoom: number) {
  const mean = (of: (p: (typeof pins)[number]) => number) => pins.reduce((sum, p) => sum + of(p), 0) / pins.length;
  const size = 256 * 2 ** zoom;
  const s = Math.sin((mean((p) => p.latitude) * Math.PI) / 180);
  return {
    x: ((mean((p) => p.longitude) + 180) / 360) * size,
    y: (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * size,
  };
}

test('받은 데이터의 어느 작품을 어떻게 확대해도 묶음이 서로 가리지 않는다', () => {
  const view = JSON.parse(readFileSync(new URL('../../contracts/public_view.json', import.meta.url), 'utf8'));
  type Place = { id: number; latitude: number | null; longitude: number; appearances: { work_id: number }[] };
  const places = (view.places as Place[]).filter((p) => p.latitude !== null);
  const works = [undefined, ...new Set(places.flatMap((p) => p.appearances.map((a) => a.work_id)))];
  for (const work of works) {
    const pins = places
      .filter((p) => !work || p.appearances.some((a) => a.work_id === work))
      .map((p) => pin(p.id, p.latitude!, p.longitude));
    for (let zoom = 6; zoom <= 21; zoom++) {
      const groups = groupPins(pins, zoom);
      // 하나도 빠지거나 두 번 나오지 않는다
      assert.deepEqual(groups.flat().map((p) => p.placeId).sort(), pins.map((p) => p.placeId).sort());
      const at = groups.map((g) => center(g, zoom));
      at.forEach((a, i) =>
        at.slice(i + 1).forEach((b) => {
          // 원의 지름은 34px이다. 40px보다 가까우면 묶고, 평균을 내는 방법이 달라 생기는 차이만 봐준다
          assert.ok(Math.hypot(a.x - b.x, a.y - b.y) > 39.5, `작품 ${work ?? '전체'}, 확대 ${zoom}`);
        }),
      );
    }
  }
});
