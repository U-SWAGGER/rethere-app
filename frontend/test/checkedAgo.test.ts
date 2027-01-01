import assert from 'node:assert/strict';
import { test } from 'node:test';
import { checkedAgo } from '../src/entities/place/lib/checkedAgo.ts';

test('마지막 확인일: 날, 달, 해로 바꾸고 다 차지 않은 달은 세지 않는다', () => {
  const today = new Date(2027, 0, 14, 0, 5);
  const cases = {
    '2027-01-15': '오늘 확인됨',
    '2027-01-14': '오늘 확인됨',
    '2027-01-13': '1일 전 확인됨',
    '2026-12-15': '30일 전 확인됨',
    '2026-12-14': '1달 전 확인됨',
    '2026-09-14': '4달 전 확인됨',
    '2026-01-15': '11달 전 확인됨',
    '2026-01-14': '1년 전 확인됨',
    '2024-06-01': '2년 전 확인됨',
  };
  for (const [date, text] of Object.entries(cases)) assert.equal(checkedAgo(date, today), text, date);
});
