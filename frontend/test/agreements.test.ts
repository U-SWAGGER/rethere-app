import assert from 'node:assert/strict';
import { test } from 'node:test';
import { agreeAll, allAgreed, canJoin } from '../src/pages/join/model/agreements.ts';

test('가입 동의: 필수 셋이면 다음으로 가고, 전체 동의는 선택까지 켰을 때만 켜진다', () => {
  const none = agreeAll(false);
  assert.ok(!canJoin(none));
  const required = { ...none, ageOver14: true, terms: true, privacy: true };
  assert.ok(canJoin(required));
  assert.ok(!allAgreed(required));
  assert.ok(allAgreed(agreeAll(true)));
});

test('가입 동의: 선택만 켜거나 필수가 하나라도 빠지면 다음으로 가지 못한다', () => {
  const none = agreeAll(false);
  assert.ok(!canJoin({ ...none, map: true, news: true, usage: true }));
  for (const key of ['ageOver14', 'terms', 'privacy'] as const) assert.ok(!canJoin({ ...agreeAll(true), [key]: false }));
});
