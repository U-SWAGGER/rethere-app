import assert from 'node:assert/strict';
import { test } from 'node:test';
import type { TripPlace } from '../src/api.ts';
import { canShare } from '../src/entities/trip/lib/route.ts';
import { fitMemo, pamphletDays, pinSpots, toSheets } from '../src/pages/trip/pamphlet/model/pamphlet.ts';

// 지어낸 장소다
const place = (id: number, day: number | null, more: Partial<TripPlace> = {}): TripPlace => ({
  id,
  day,
  date: null,
  time: null,
  kind: 'PLACE',
  hidden: false,
  placeId: id,
  name: `가짜 ${id}`,
  visitState: 'OPEN',
  access: null,
  latitude: 10,
  longitude: 20,
  memo: null,
  closedDays: null,
  warnings: [],
  warningChecked: false,
  ...more,
});
const ids = (days: { places: { id: number }[] }[]) => days.map((d) => d.places.map((x) => x.id));

test('날짜마다 갈 곳을 일정의 순서대로 넣고, 빈 날도 남긴다', () => {
  const places = [place(2, 1, { time: '10:00', memo: '일찍 가기' }), place(1, 1), place(3, 3)];
  const days = pamphletDays(['1월 30일 토요일', '1월 31일 일요일', '2월 1일 월요일'], places, canShare);
  assert.deepEqual(ids(days), [[2, 1], [], [3]]);
  assert.deepEqual(days.map((d) => d.date), ['1월 30일 토요일', '1월 31일 일요일', '2월 1일 월요일']);
  assert.deepEqual(days[0]!.places[0], { id: 2, placeId: 2, name: '가짜 2' });
});

test('볼 수 없는 장소, 없어진 곳, 숙소와 식사, 날짜를 안 정한 곳은 메모까지 넣지 않는다', () => {
  const places = [
    place(1, 1, { hidden: true, name: null, memo: '새면 안 되는 글' }),
    place(2, 1, { visitState: 'GONE' }),
    place(3, 1, { kind: 'LODGING' }),
    place(4, 1, { kind: 'MEAL' }),
    place(5, 1, { kind: 'ETC' }),
    place(6, null),
    place(7, 1),
  ];
  const days = pamphletDays(['1월 14일 목요일'], places, canShare);
  assert.deepEqual(ids(days), [[7]]);
  // 좌표와 메모처럼 쓰지 않는 값은 넘기지 않는다
  assert.deepEqual(Object.keys(days[0]!.places[0]!), ['id', 'placeId', 'name']);
});

const day = (n: number, list: number[]) => ({
  day: n,
  date: '',
  places: list.map((id) => ({ id, placeId: id, name: '' })),
});
const show = (sheets: ReturnType<typeof toSheets>) =>
  sheets.map((rows) => rows.map((r) => (r.place ? `${r.no}번` : `${r.day}일${r.free ? ' 빈 날' : ''}`)));

test('자리가 모자라면 다음 장에 날짜를 다시 적고 잇는다. 빠지는 곳이 없다', () => {
  const stops = new Map([1, 2, 3, 4, 5].map((id) => [id, 40]));
  stops.set(9, 500);
  const sheets = toSheets([day(1, [1, 2, 3]), day(2, []), day(3, [4, 9, 5])], stops, 200);
  // 날짜 줄만 앞 장의 끝에 남지 않는다
  assert.deepEqual(show(sheets), [['1일', '1번', '2번', '3번'], ['2일 빈 날', '3일', '4번'], ['3일', '5번'], ['3일', '6번']]);
});

test('한 장에 장소는 10곳까지다', () => {
  const ids = Array.from({ length: 21 }, (_, i) => i + 1);
  const sheets = toSheets([day(1, ids)], new Map(), 1000);
  assert.deepEqual(sheets.map((s) => s.length), [11, 11, 2]);
});

test('순서 그림의 핀은 장소가 많아도 칸 안에 있고 아래로 내려간다', () => {
  for (const n of [0, 1, 2, 10]) {
    const spots = pinSpots(n);
    assert.equal(spots.length, n);
    assert.ok(spots.every((p, i) => p.y <= 179.6 && (i === 0 || p.y - spots[i - 1]!.y >= 14)));
  }
});

test('메모는 6줄까지만 받는다', () => {
  assert.equal(fitMemo('가\n나'), '가\n나');
  assert.equal(fitMemo('\n'.repeat(50)).split('\n').length, 6);
});
