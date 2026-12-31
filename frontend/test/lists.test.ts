import assert from 'node:assert/strict';
import { test } from 'node:test';
import { pickList } from '../src/entities/list/model/lists.ts';
import type { Lists } from '../src/entities/list/model/lists.ts';

test('저장한 곳: 고른 목록의 장소만 저장한 순서대로 주고, 없는 목록이면 전부 준다', () => {
  const data = {
    lists: [
      { id: 1, name: '저장한 곳', isDefault: true, placeIds: [30, 20, 10] },
      { id: 2, name: '주말에 갈 곳', isDefault: false, placeIds: [10, 30] },
    ],
    places: [30, 20, 10].map((placeId) => ({ placeId })),
  } as Lists;
  const ids = (id: number) => pickList(data, id).places.map((p) => p.placeId);
  assert.deepEqual(ids(2), [30, 10]);
  for (const id of [0, 1, 99, NaN]) assert.deepEqual(ids(id), [30, 20, 10]);
  assert.equal(pickList(data, 1).list, undefined);
});
