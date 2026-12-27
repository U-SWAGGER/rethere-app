import assert from 'node:assert/strict';
import { test } from 'node:test';
import { cards, myPrevious, notice } from '../src/settlement.ts';
import type { Settlement, Transfer } from '../src/settlement.ts';

// docs/18의 예. 이름과 금액은 지어낸 것이다. 주희가 받고, 현우와 수빈이 보내고, 민지는 주고받을 것이 없다
const [주희, 현우, 수빈, 민지] = [1, 2, 3, 4];
const pay = (fromId: number, amount: number, more: Partial<Transfer> = {}): Transfer => ({
  fromId,
  toId: 주희,
  amount,
  sent: false,
  received: false,
  done: false,
  checkable: true,
  ...more,
});
const settlement = (more: Partial<Settlement> = {}): Settlement => ({
  revision: 17,
  state: 'IN_PROGRESS',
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
  previousChecks: [],
  ...more,
});
const note = (t: Partial<Transfer>, from = 현우) => cards(settlement({ transfers: [pay(from, 1, t)] })).find((c) => c.id === from)!.lines[0].note;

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

test('누를 것은 내 칸에만 있다. 보낼 사람은 송금 완료, 받을 사람은 받았어요다', () => {
  const actions = (me: number) => cards(settlement({ me })).map((c) => c.lines.map((l) => l.action?.type));
  assert.deepEqual(actions(현우), [['SENT'], [undefined, undefined], [undefined], []]);
  assert.deepEqual(actions(주희), [['RECEIVED', 'RECEIVED'], [undefined], [undefined], []]);
  assert.deepEqual(actions(민지).flat().filter(Boolean), []);
});

test('줄마다 어디까지 됐는지 알려준다', () => {
  assert.equal(note({}), '아직 보내지 않았어요');
  assert.equal(note({}, 수빈), '보낼 사람이 누를 수 없어, 받은 사람이 확인하면 끝나요');
  assert.equal(note({ sent: true }), '보냈다고 했어요. 받은 사람의 확인을 기다려요');
  assert.equal(note({ received: true, done: true }), '받은 사람이 확인했어요');
  assert.equal(note({ sent: true, done: true }), '받을 사람이 확인할 수 없어 보낸 확인만으로 끝났어요');
  assert.equal(note({ checkable: false }), '두 사람 모두 앱에서 확인할 수 없어요');
});

test('계산하지 않은 것, 보낼 돈이 없는 것, 모두 끝난 것을 다르게 알린다', () => {
  assert.equal(notice(settlement()), undefined);
  assert.match(notice(settlement({ state: 'MISSING_PAYERS', missingPayers: 2, transfers: [] }))!, /60,000원.*2건/);
  assert.equal(notice(settlement({ state: 'NOTHING_TO_SEND', transfers: [] })), '정산할 금액이 없습니다');
  assert.equal(notice(settlement({ state: 'NOTHING_TO_SEND', total: 0, transfers: [] })), '아직 적은 지출이 없어요.');
  assert.equal(notice(settlement({ state: 'DONE' })), '정산 완료');
  assert.doesNotMatch(notice(settlement({ state: 'UNCHECKABLE_LEFT' }))!, /정산 완료/);
});

test('풀린 확인은 나와 주고받은 것만 보이고, 내가 누른 것만 지울 수 있다', () => {
  const check = { fromId: 현우, fromName: '현우', toId: 주희, toName: '주희', amount: 20000, checkedAt: '2027-01-16T04:10:00Z' };
  const previousChecks = [
    { ...check, type: 'SENT' as const },
    { ...check, type: 'RECEIVED' as const },
    { ...check, fromId: 수빈, fromName: '수빈', type: 'RECEIVED' as const },
  ];
  const see = (me: number) => myPrevious(settlement({ me, previousChecks })).map((p) => [p.own, p.text]);
  assert.deepEqual(see(현우), [
    [true, '주희에게 20,000원을 보냈다고 표시했어요'],
    [false, '주희 님이 20,000원을 받았다고 표시했어요'],
  ]);
  assert.deepEqual(see(주희), [
    [false, '현우 님이 20,000원을 보냈다고 표시했어요'],
    [true, '현우에게 20,000원을 받았다고 표시했어요'],
    [true, '수빈에게 20,000원을 받았다고 표시했어요'],
  ]);
  assert.deepEqual(see(민지), []);
});
