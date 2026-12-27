import assert from 'node:assert/strict';
import test from 'node:test';
import { pinQuery } from '../src/pinQuery.ts';

const at = (lat: number, lng: number) => ({ lat: () => lat, lng: () => lng });
const box = (sw: number[], ne: number[]) => ({ getSW: () => at(sw[0], sw[1]), getNE: () => at(ne[0], ne[1]) });

test('보이는 범위와 보던 작품을 보낸다', () => {
  assert.equal(pinQuery(box([1, 2], [3, 4]), '7'), 'south=1&west=2&north=3&east=4&workId=7');
  assert.equal(pinQuery(box([1, 2], [3, 4]), null), 'south=1&west=2&north=3&east=4');
});

test('작품 번호가 아니면 보내지 않는다', () => {
  for (const work of ['', 'a', '-1', '1&x=1', '99999999999'])
    assert.equal(pinQuery(box([1, 2], [3, 4]), work), 'south=1&west=2&north=3&east=4');
});

test('세계 밖으로 나간 범위는 서버가 받는 만큼으로 줄인다', () => {
  assert.equal(pinQuery(box([-95, -200], [95, 200]), null), 'south=-90&west=-180&north=90&east=180');
});
