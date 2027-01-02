import assert from 'node:assert/strict';
import { test } from 'node:test';
import { alreadyIn, cannotAdd } from '../src/features/add-saved-place/model/savedRow.ts';

test('저장한 곳: 볼 수 없는 곳, 없어진 곳, 출입 불가인 곳만 담지 못한다', () => {
  assert.match(cannotAdd({ name: null, visitState: null, access: null })!, /볼 수 없어서/);
  assert.match(cannotAdd({ name: '가', visitState: 'GONE', access: '자유' })!, /없어진 곳/);
  assert.match(cannotAdd({ name: '가', visitState: 'BLOCKED', access: '불가' })!, /방문할 수 없는/);
  // 사유지와 통제는 서버가 한 번 묻고 담는다. 모르는 곳은 그대로 담는다
  for (const access of ['사유지', '통제'] as const)
    assert.equal(cannotAdd({ name: '가', visitState: 'BLOCKED', access }), undefined);
  assert.equal(cannotAdd({ name: '가', visitState: 'WAITING', access: '모름' }), undefined);
  assert.equal(cannotAdd({ name: '가', visitState: 'OPEN', access: '자유' }), undefined);
});

test('저장한 곳: 이미 일정의 며칠째에 있는지 날짜 순서로 적는다', () => {
  const places = [
    { placeId: 1, day: 3 },
    { placeId: 1, day: null },
    { placeId: 1, day: 1 },
    { placeId: 1, day: 3 },
    { placeId: 2, day: null },
    { placeId: null, day: 2 }, // 숙소나 볼 수 없는 장소
  ];
  assert.equal(alreadyIn(places, 1), '일정에 있어요: 1일, 3일, 날짜 안 정함');
  assert.equal(alreadyIn(places, 2), '일정에 있어요: 날짜 안 정함');
  assert.equal(alreadyIn(places, 9), undefined);
  assert.equal(alreadyIn([], 1), undefined);
});
