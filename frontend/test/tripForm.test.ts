import assert from 'node:assert/strict';
import { test } from 'node:test';
import { firstForm, wrongField } from '../src/pages/trip/form/model/tripForm.ts';

const trip = { id: 1, title: '지어낸 여행', startDate: '2027-01-30', endDate: '2027-01-31', owner: true, placeCount: 0 };

test('여행 수정: 하루 여행은 오는 날을 비워 둔다', () => {
  assert.deepEqual(firstForm(trip), { title: '지어낸 여행', start: '2027-01-30', end: '2027-01-31' });
  assert.deepEqual(firstForm({ ...trip, endDate: '2027-01-30' }), { title: '지어낸 여행', start: '2027-01-30', end: '' });
  assert.deepEqual(firstForm(), { title: '', start: '', end: '' });
});

test('여행 만들기: 틀린 칸을 위에서부터 하나 가리킨다', () => {
  assert.equal(wrongField({ title: ' ', start: '', end: '' }), 'title');
  assert.equal(wrongField({ title: '여행', start: '', end: '' }), 'start');
  assert.equal(wrongField({ title: '여행', start: '2027-01-30', end: '2027-01-29' }), 'end');
});
