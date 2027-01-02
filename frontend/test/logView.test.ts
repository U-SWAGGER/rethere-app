import assert from 'node:assert/strict';
import { test } from 'node:test';
import { placeCount, waitingText } from '../src/pages/trip-log/model/logView.ts';

test('여행 기록: 리뷰가 없는 곳은 세 곳까지 이름을 적는다', () => {
  assert.equal(waitingText(['가', '나', '다']), '가, 나, 다의 리뷰가 아직 없어요');
  assert.equal(waitingText(['가', '나', '다', '라', '마']), '가, 나, 다 외 2곳의 리뷰가 아직 없어요');
});

test('여행 기록: 한 곳에 여러 번 써도 한 곳으로 센다', () => {
  assert.equal(placeCount([{ placeId: 1 }, { placeId: 2 }, { placeId: 1 }]), 2);
});
