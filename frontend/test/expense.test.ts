import assert from 'node:assert/strict';
import { test } from 'node:test';
import type { Expense } from '../src/api.ts';
import { amountText, changes, EMPTY, problem, toBody, toForm } from '../src/pages/trip/plan/model/expense.ts';

// 이름과 금액은 지어낸 것이다
const lodging: Expense = {
  id: 1,
  name: '숙소',
  amount: 120000,
  payerId: 7,
  payerName: '주희',
  spentOn: '2027-01-14',
  memo: '조식 포함',
};

test('금액은 숫자만 받고 쉼표를 넣는다', () => {
  assert.equal(amountText('12000'), '12,000');
  assert.equal(amountText('1,2000원'), '12,000');
  assert.equal(amountText('007'), '7');
  assert.equal(amountText('가나'), '');
  assert.equal(amountText('1234567890'), '123,456,789');
  // 소수점을 지우기만 하면 백 배가 된다
  assert.equal(amountText('12000.00'), '12,000');
});

test('항목과 금액만 있으면 저장할 수 있다', () => {
  assert.equal(problem(EMPTY), '지출 항목과 금액을 적어 주세요.');
  assert.equal(problem({ ...EMPTY, name: ' ', amount: '1' }), '지출 항목을 적어 주세요.');
  assert.equal(problem({ ...EMPTY, name: '점심' }), '금액을 적어 주세요.');
  assert.equal(problem({ ...EMPTY, name: '점심', amount: '0' }), '금액을 적어 주세요.');
  assert.equal(problem({ ...EMPTY, name: '점심', amount: '1' }), '');
  assert.deepEqual(toBody({ ...EMPTY, name: ' 점심 ', amount: '12,000', memo: '  ' }), {
    name: '점심',
    amount: 12000,
    payerId: null,
    spentOn: null,
    memo: null,
  });
});

test('지운 지출을 그대로 다시 보낸다', () => {
  assert.deepEqual(toBody(toForm(lodging)), {
    name: '숙소',
    amount: 120000,
    payerId: 7,
    spentOn: '2027-01-14',
    memo: '조식 포함',
  });
});

test('고친 값만 보낸다', () => {
  assert.deepEqual(changes(lodging, toForm(lodging)), {});
  assert.deepEqual(changes(lodging, { ...toForm(lodging), amount: '130,000' }), { amount: 130000 });
  // 비운 값은 빼지 않고 null로 보낸다
  assert.deepEqual(changes(lodging, { ...toForm(lodging), payer: '', date: '', memo: ' ' }), {
    payerId: null,
    spentOn: null,
    memo: null,
  });
});
