import assert from 'node:assert/strict';
import { test } from 'node:test';
import { pinsOf } from '../src/pages/records/model/pinsOf.ts';

test('내 기록의 지도: 같은 장소는 핀 하나, 볼 수 없거나 위치를 공개하지 않는 곳은 찍지 않는다', () => {
  const at = (placeId: number, latitude: number | null) =>
    ({ place: { placeId, name: `장소 ${placeId}`, visitState: 'OPEN', access: '자유', latitude, longitude: latitude } }) as const;
  assert.deepEqual(
    pinsOf([at(1, 37), at(1, 37), { place: null }, at(2, null), at(3, 0)]).map((p) => p.placeId),
    [1, 3],
  );
});
