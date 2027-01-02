import assert from 'node:assert/strict';
import { test } from 'node:test';
import { canPickDay, dayOfNew, newTripError } from '../src/features/add-to-trip/model/newTrip.ts';

const form = { title: '강릉 여행', start: '2027-01-14', end: '2027-01-15', day: '' };

test('새 여행: 적지 않았거나 날짜가 이상하면 까닭을 준다', () => {
  assert.equal(newTripError(form, 2), undefined);
  assert.equal(newTripError({ ...form, title: '  ' }, 2), '여행 이름을 적어 주세요.');
  assert.equal(newTripError({ ...form, start: '' }, 1), '가는 날을 골라 주세요.');
  assert.equal(newTripError({ ...form, end: '2027-01-13' }, 0), '오는 날이 가는 날보다 빨라요.');
  assert.equal(newTripError({ ...form, end: '2027-02-14' }, 32), '여행은 31일까지 만들 수 있어요.');
  assert.equal(newTripError({ ...form, end: '' }, 1), undefined);
});

test('담을 날: 하루 여행은 묻지 않고 1일에 담는다', () => {
  assert.equal(canPickDay(1), false);
  assert.equal(dayOfNew(form, 1), 1);
});

test('담을 날: 여러 날이면 고른 날에, 고르지 않았으면 날짜를 안 정한 곳에 담는다', () => {
  assert.equal(canPickDay(2), true);
  assert.equal(canPickDay(32), false);
  assert.equal(dayOfNew({ ...form, day: '2' }, 2), 2);
  assert.equal(dayOfNew(form, 2), null);
});
