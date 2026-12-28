import assert from 'node:assert/strict';
import { test } from 'node:test';
import { publicLots, sql } from './parking.mjs';

// 모두 지어낸 값이다
const record = (more) => ({ 주차장명: '가짜 주차장', 주차장구분: '공영', 위도: '35.1', 경도: '127.1', 소재지지번주소: '지어낸시 1', ...more });

test('공영만 쓰고, 거주자우선과 좌표가 틀린 것, 겹친 것은 뺀다', () => {
  const lots = publicLots([
    record(),
    record(),
    record({ 주차장구분: '민영' }),
    record({ 위도: '' }),
    record({ 위도: '127.1', 경도: '35.1' }),
    record({ 주차장명: ' ' }),
    record({ 주차장명: '가짜동 거주자우선주차장' }),
    record({ 특기사항: '거주자주차제 전용', 위도: '35.2' }),
  ]);
  assert.deepEqual(lots, [{ name: '가짜 주차장', address: '지어낸시 1', at: [35.1, 127.1] }]);
});

test('SQL: 이름의 따옴표를 막고, 넣을 것이 없으면 멈춘다', () => {
  const out = sql([{ name: "a'b", address: null, at: [35.1, 127.1] }], '2026-01-02');
  assert.ok(out.includes("('a''b', NULL, 35.100000, 127.100000, '2026-01-02');"));
  assert.throws(() => sql([], '2026-01-02'));
});
