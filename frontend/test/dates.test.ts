import assert from 'node:assert/strict';
import { test } from 'node:test';
import { ago } from '../src/shared/lib/dates.ts';

test('고친 때: 분, 시간, 날로 바꾸고 다 차지 않은 것은 세지 않는다', () => {
  const now = Date.parse('2027-01-14T12:00:00Z');
  const cases = {
    // 기기의 시계가 늦으면 앞날로 보인다
    '2027-01-14T12:03:00Z': '방금',
    '2027-01-14T11:59:01Z': '방금',
    '2027-01-14T11:59:00Z': '1분 전',
    '2027-01-14T20:50:00+09:00': '10분 전',
    '2027-01-14T11:00:01Z': '59분 전',
    '2027-01-14T11:00:00Z': '1시간 전',
    '2027-01-13T12:00:01Z': '23시간 전',
    '2027-01-13T12:00:00Z': '1일 전',
    '2026-12-14T12:00:00Z': '31일 전',
  };
  for (const [at, text] of Object.entries(cases)) assert.equal(ago(at, now), text, at);
});
