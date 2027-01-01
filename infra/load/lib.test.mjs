import assert from 'node:assert/strict';
import { test } from 'node:test';
import { delays, judge, match, percentile, received, spread } from './lib.mjs';
import { plan, shift, stageAt, watchedTrip } from './plan.js';

const edits = (...froms) => froms.map((from) => ({ from, step: '10' }));
const ms = (result) => result.matched.map((m) => m.ms);

test('알림을 수정과 차례대로 맞춘다', () => {
  const result = match(edits(1000, 3000, 5000), [1010, 3020, 5005]);
  assert.deepEqual(ms(result), [10, 20, 5]);
  assert.deepEqual([result.late, result.extra], [0, 0]);
});
test('답보다 알림이 먼저 와도 보낸 때부터 센다', () => assert.deepEqual(ms(match(edits(1000), [1000])), [0]));
test('가운데 알림이 빠지면 그 수정이 빠진 것이 된다', () => assert.deepEqual(ms(match(edits(1000, 3000, 5000), [1010, 5005])), [10, null, 5]));
test('마지막 알림이 빠진 것도 안다', () => assert.deepEqual(ms(match(edits(1000, 3000), [1010])), [10, null]));
test('다음 수정보다 늦게 왔으면 늦은 것으로 센다', () => {
  const result = match(edits(1000, 3000), [3500, 3600]);
  assert.deepEqual([ms(result), result.late], [[2500, 600], 1]);
});
test('한 번 고친 것을 두 번 알리면 남는다', () => assert.equal(match(edits(1000, 3000), [1010, 1020, 3010]).extra, 1));

test('연결을 열기 전과 닫은 뒤의 수정은 세지 않는다', () => {
  const list = [500, 2000, 9000, 20_000].map((from) => ({ from, edit: 1, ok: true })).concat({ from: 3000, edit: 2, ok: true }, { from: 4000, edit: 1, ok: false });
  const result = received({ tripId: 1, opens: [{ to: 1000 }], closed: 10_000, changed: [2010, 9010] }, list);
  assert.deepEqual([ms(result), result.extra], [[10], 0]);
});
test('열려 있는데 오지 않은 것은 센다', () =>
  assert.deepEqual(ms(received({ tripId: 1, opens: [{ to: 1000 }], closed: 10_000, changed: [] }, [{ from: 2000, edit: 1, ok: true }])), [null]));

test('백분위', () => {
  assert.equal(percentile([], 0.95), null);
  assert.equal(percentile([3, 1, 2], 0.5), 2);
  assert.equal(percentile([0, 100], 0.95), 95);
});
test('오지 않은 알림은 p95를 망친다', () => {
  const list = [...Array(9).fill({ ms: 10 }), { ms: null }];
  assert.deepEqual([delays(list).p50, delays(list).p95, delays(list).missing], [10, Infinity, 1]);
});

const good = () => ({
  flows: { browse: { count: 9, p95: 100, failed: 0 }, edit: { count: 9, p95: 100, failed: 0 } },
  apis: { a: { flow: 'browse', count: 9, p95: 100, failed: 0 }, b: { flow: 'edit', count: 9, p95: 900, failed: 0 } },
  events: { count: 9, p95: 100, missing: 0 },
});
test('모두 기준 안이면 합격이다', () => assert.deepEqual(judge(good()), { pass: true, reasons: [] }));
for (const [name, change] of [
  ['전체는 빨라도 API 하나가 느리면', (s) => (s.apis.a.p95 = 501)],
  ['API 하나만 1%가 실패하면', (s) => (s.apis.b.failed = 0.01)],
  ['알림이 하나라도 안 오면', (s) => (s.events.missing = 1)],
  ['알림이 늦으면', (s) => (s.events.p95 = Infinity)],
  ['잰 것이 없으면', (s) => (s.flows.edit.count = 0)],
]) test(`${name} 불합격이다`, () => {
  const stage = good();
  change(stage);
  assert.equal(judge(stage).pass, false);
});

for (const mode of ['quick', 'full']) test(`${mode}의 계획`, () => {
  const p = plan(mode);
  assert.deepEqual(p.stages.filter((s) => s.judge).map((s) => s.name), ['10', '30', '50']);
  for (const s of p.stages) assert.equal(s.browse + s.edit + s.watch, s.users);
  assert.deepEqual(p.stages.find((s) => s.name === '50'), { ...p.stages.find((s) => s.name === '50'), browse: 35, edit: 10, watch: 5 });
  // 사람 수를 바꾸는 시간은 어느 단계에도 들지 않는다
  for (const s of p.stages) {
    assert.equal(stageAt(p, s.from - 0.1), 'ramp');
    assert.equal(stageAt(p, s.from), s.name);
    assert.equal(stageAt(p, s.to), 'ramp');
  }
  // 단계마다 고치는 사람의 수가 맞다
  for (const s of p.stages) {
    const now = Array.from({ length: p.maxEdit }, (_, i) => shift(p, 'edit', i)).filter((x) => x.from <= s.from && x.to >= s.to);
    assert.equal(now.length, s.edit, s.name);
  }
});
test('함께 보는 사람의 반은 첫 여행을, 나머지는 서로 다른 여행을 연다', () =>
  assert.deepEqual([0, 1, 2, 3, 4, 5].map(watchedTrip), [0, 1, 0, 2, 0, 3]));
test('여러 번 잰 값', () => assert.deepEqual(spread([3, 1, null, 2]), { median: 2, min: 1, max: 3 }));
