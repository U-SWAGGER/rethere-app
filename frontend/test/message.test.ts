// npm test로 돌린다. Node가 TypeScript를 바로 읽어서 시험 도구를 따로 설치하지 않는다
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { basicMessage, blanks, KAKAO_LIMIT, KINDS, settlementToKakao, toKakao } from '../src/features/send-message/lib/message.ts';
import type { MessageTrip } from '../src/features/send-message/lib/message.ts';

// 총액, 인원, 보낼 돈은 docs/02의 계산 예와 같다. 지출 이름은 지어냈다
const trip: MessageTrip = {
  id: 7,
  title: '강릉 여행',
  startDate: '2026-12-20',
  endDate: '2026-12-22',
  days: [['가 방파제', '나 책방'], []],
  expenses: [
    { name: '숙소', amount: 144000 },
    { name: '저녁', amount: 96000 },
  ],
  settlement: {
    total: 240000,
    memberCount: 4,
    perPerson: 60000,
    transfers: [
      { from: '현우', to: '주희', amount: 24000 },
      { from: '수빈', to: '주희', amount: 60000 },
    ],
  },
  planUrl: 'https://rethere.example/t/a',
  settleUrl: 'https://rethere.example/s/a',
};

test('정산: 지출 목록, 총액, 보낼 돈, 계좌 칸, 링크가 들어간다', () => {
  assert.equal(
    basicMessage('cost', trip),
    [
      '강릉 여행 경비 정산이에요.',
      '12월 20일 – 22일',
      '',
      '- 숙소 144,000원',
      '- 저녁 96,000원',
      '총 지출 240,000원',
      '',
      '현우 → 주희 24,000원',
      '수빈 → 주희 60,000원',
      '',
      '보낼 계좌: ',
      '',
      '정산 내역 https://rethere.example/s/a',
    ].join('\n'),
  );
});

test('정산: 200자까지는 목록을 두고, 넘으면 목록만 뺀다', () => {
  const named = (length: number) =>
    basicMessage('cost', { ...trip, expenses: [{ name: '가'.repeat(length), amount: 240000 }] });
  const room = KAKAO_LIMIT - named(0).length;
  assert.equal(named(room).length, KAKAO_LIMIT);
  assert.match(named(room), /^- 가+ 240,000원$/m);
  assert.doesNotMatch(named(room + 1), /^- /m);
  assert.match(named(room + 1), /총 지출 240,000원\n\n현우 → 주희 24,000원/);
});

test('정산: 보낼 돈이 없으면 한 사람당 금액, 혼자거나 지출이 없으면 총액만 적는다', () => {
  const cost = (settlement: Partial<MessageTrip['settlement']>) =>
    basicMessage('cost', { ...trip, settlement: { ...trip.settlement, transfers: [], ...settlement } });
  assert.match(cost({}), /총 지출 240,000원\n한 사람당 60,000원\n/);
  assert.doesNotMatch(cost({ memberCount: 1, perPerson: 240000 }), /한 사람당/);
  assert.doesNotMatch(cost({ total: 0, perPerson: 0 }), /한 사람당/);
});

test('일정: 날짜마다 장소 이름만 적고, 빈 날은 자유 시간이다', () => {
  assert.equal(
    basicMessage('plan', trip),
    '강릉 여행 일정이에요.\n12월 20일 – 22일\n\n1일: 가 방파제, 나 책방\n2일: 자유 시간\n\n일정 보기 https://rethere.example/t/a',
  );
});

test('날짜: 하루면 하루만, 달이 바뀌면 달까지 적는다', () => {
  const plan = (startDate: string, endDate: string) => basicMessage('plan', { ...trip, startDate, endDate }).split('\n')[1];
  assert.equal(plan('2026-12-05', '2026-12-05'), '12월 5일');
  assert.equal(plan('2026-12-30', '2027-01-02'), '12월 30일 – 1월 2일');
});

test('주소가 없으면 링크 줄을 넣지 않는다', () => {
  const noLinks = { ...trip, planUrl: undefined, settleUrl: undefined };
  for (const { kind } of KINDS) assert.doesNotMatch(basicMessage(kind, noLinks), /https?:|undefined|내역 $|보기 $/);
});

test('채우지 않은 줄을 찾는다', () => {
  assert.deepEqual(blanks(basicMessage('cost', trip)), ['보낼 계좌']);
  assert.deepEqual(blanks(basicMessage('meet', trip)), ['시간', '장소']);
  assert.deepEqual(blanks(basicMessage('change', trip)), ['바뀌기 전', '바뀐 뒤', '이유']);
  assert.deepEqual(blanks('시간: 10시\n:\n끝'), []);
});

test('카카오톡: 링크 줄은 글에서 빼고 단추로 붙인다', () => {
  const cost = toKakao(basicMessage('cost', trip), trip);
  assert.doesNotMatch(cost.text, /https?:|정산 내역/);
  assert.match(cost.text, /보낼 계좌:$/);
  assert.deepEqual([cost.path, cost.button], ['/s/a', '정산 내역 보기']);
  const plan = toKakao(`${basicMessage('plan', trip)}\n\n늦지 마세요`, trip);
  assert.match(plan.text, /2일: 자유 시간\n\n늦지 마세요$/);
  assert.deepEqual([plan.path, plan.button], ['/t/a', '일정 보기']);
});

test('카카오톡: 링크 줄이 없거나 지웠으면 일행만 보는 여행 화면을 연다', () => {
  const trips = { path: '/trips/7', button: '여행 보기' };
  assert.deepEqual(toKakao('내일 만나요', trip), { text: '내일 만나요', ...trips });
  const noLink = basicMessage('plan', trip).replace(/\n\n일정 보기.*/, '');
  assert.deepEqual(toKakao(noLink, trip), { text: noLink, ...trips });
  assert.deepEqual(toKakao('안녕', { ...trip, planUrl: undefined, settleUrl: undefined }), { text: '안녕', ...trips });
});

test('카카오톡: 링크 줄만 남은 글은 비우지 않는다', () => {
  assert.equal(toKakao('일정 보기 https://rethere.example/t/a', trip).text, '일정 보기 https://rethere.example/t/a');
});

test('정산 상세: 계좌 칸 없이 보내고, 200자가 넘으면 한 사람당 금액만 적는다', () => {
  assert.deepEqual(settlementToKakao(trip), {
    text: '강릉 여행 경비 정산이에요.\n12월 20일 – 22일\n\n총 지출 240,000원\n\n현우 → 주희 24,000원\n수빈 → 주희 60,000원',
    path: '/trips/7/settlement',
    button: '정산 내역 보기',
  });
  const many = Array.from({ length: 9 }, () => ({ from: '가'.repeat(12), to: '나'.repeat(12), amount: 1000 }));
  const { text } = settlementToKakao({ ...trip, settlement: { ...trip.settlement, transfers: many } });
  assert.match(text, /총 지출 240,000원\n한 사람당 60,000원$/);
  assert.ok(text.length <= KAKAO_LIMIT);
});
