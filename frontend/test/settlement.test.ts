import assert from 'node:assert/strict';
import { test } from 'node:test';
import { cards, notice } from '../src/entities/settlement/lib/settlement.ts';
import type { Settlement } from '../src/shared/api/dto/trip.ts';

// docs/18의 예. 이름과 금액은 지어낸 것이다. 주희가 받고, 현우와 수빈이 보내고, 민지는 주고받을 것이 없다
const [주희, 현우, 수빈, 민지] = [1, 2, 3, 4];
const pay = (fromId: number, amount: number) => ({ fromId, toId: 주희, amount });
const settlement = (more: Partial<Settlement> = {}): Settlement => ({
  revision: 17,
  total: 240000,
  memberCount: 4,
  perPerson: 60000,
  missingPayers: 0,
  me: 현우,
  members: [
    { id: 주희, name: '주희', status: 'JOINED' },
    { id: 현우, name: '현우', status: 'JOINED' },
    { id: 수빈, name: '수빈', status: 'NAME_ONLY' },
    { id: 민지, name: '민지', status: 'JOINED' },
  ],
  transfers: [pay(현우, 24000), pay(수빈, 60000)],
  ...more,
});

test('내 칸이 맨 위이고 나머지는 순서 그대로다', () => {
  assert.deepEqual(cards(settlement()).map((c) => c.name), ['현우', '주희', '수빈', '민지']);
  // 정산에서 빠진 사람은 자기 칸이 없다
  assert.deepEqual(cards(settlement({ me: 9 })).map((c) => c.name), ['주희', '현우', '수빈', '민지']);
});

test('사람마다 합계와 줄이 있고, 주고받을 것이 없으면 비어 있다', () => {
  const all = cards(settlement());
  assert.deepEqual(all.map((c) => c.sum), ['보낼 돈 24,000원', '받을 돈 84,000원', '보낼 돈 60,000원', '']);
  assert.deepEqual(all[1].lines.map((l) => l.title), ['현우에게 받을 돈', '수빈에게 받을 돈']);
  assert.equal(all[0].lines[0].title, '주희에게 보낼 금액');
  assert.equal(all[3].lines.length, 0);
});

test('내가 보낼 금액만 복사할 수 있다', () => {
  const copyable = (me: number) => cards(settlement({ me })).map((c) => c.lines.map((l) => l.copyable));
  assert.deepEqual(copyable(현우), [[true], [false, false], [false], []]);
  assert.deepEqual(copyable(주희), [[false, false], [false], [false], []]);
});

test('계산하지 않은 것, 보낼 돈이 없는 것, 지출이 없는 것을 다르게 알린다', () => {
  assert.equal(notice(settlement()), undefined);
  assert.match(notice(settlement({ missingPayers: 2, transfers: [] }))!, /60,000원.*2건/);
  assert.equal(notice(settlement({ transfers: [] })), '정산할 금액이 없습니다');
  assert.equal(notice(settlement({ total: 0, transfers: [] })), '아직 적은 지출이 없어요.');
});
