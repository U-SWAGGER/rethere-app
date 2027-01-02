import assert from 'node:assert/strict';
import { test } from 'node:test';
import { progress, sameWork } from '../src/entities/place-request/model/placeRequest.ts';

test('찾기 요청: 띄어쓰기와 대소문자가 달라도 같은 작품이고, 한 글자로는 맞춰 보지 않는다', () => {
  assert.ok(sameWork('지어낸 Drama', '지어낸dr'));
  assert.ok(!sameWork('지어낸 드라마', '지'));
  assert.ok(!sameWork('지어낸 드라마', '  '));
  assert.ok(!sameWork('지어낸 드라마', '다른 것'));
});

test('찾기 요청: 단계와, 닫은 까닭', () => {
  assert.deepEqual(progress({ status: 'WAITING', closeReason: null }), { step: 0 });
  assert.deepEqual(progress({ status: 'DONE', closeReason: null }), { step: 2 });
  assert.equal(progress({ status: 'CLOSED', closeReason: 'HOME' }).closed, '누군가 사는 집이라 올리지 않아요');
  assert.equal(progress({ status: 'CLOSED', closeReason: 'NOT_FOUND' }).closed, '장소를 찾지 못했어요');
});
