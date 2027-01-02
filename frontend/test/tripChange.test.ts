import assert from 'node:assert/strict';
import { test } from 'node:test';
import { tripChangeText } from '../src/pages/trip/plan/model/tripChange.ts';

test('누가 어디에서 무엇을 했는지 한 줄로 적는다', () => {
  assert.equal(tripChangeText({ name: '민지', area: 'PLAN', action: 'ADDED' }), '민지 님이 일정을 추가했어요');
  assert.equal(tripChangeText({ name: '현우', area: 'MEMO', action: 'REMOVED' }), '현우 님이 메모를 삭제했어요');
  assert.equal(tripChangeText({ name: '하린', area: 'EXPENSE', action: 'EDITED' }), '하린 님이 정산에서 지출을 수정했어요');
});

test('탈퇴한 사람은 이름 없이 적는다', () => {
  assert.equal(tripChangeText({ name: null, area: 'MEMO', action: 'ADDED' }), '탈퇴한 일행이 메모를 추가했어요');
});
