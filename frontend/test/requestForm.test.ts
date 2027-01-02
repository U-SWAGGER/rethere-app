import assert from 'node:assert/strict';
import { test } from 'node:test';
import { EMPTY, failText, missing, toBody } from '../src/pages/request/model/requestForm.ts';

test('찾기 요청: 작품 이름과 장면은 꼭 적는다. 빈칸만 적은 것은 적지 않은 것이다', () => {
  assert.ok(missing({ ...EMPTY, workTitle: '지어낸 드라마', scene: '  ' }));
  assert.ok(missing({ ...EMPTY, scene: '지어낸 장면' }));
  assert.equal(missing({ ...EMPTY, workTitle: '지어낸 드라마', scene: '지어낸 장면' }), undefined);
});

test('찾기 요청: 줄을 바꿔 적은 장면은 한 줄로 보낸다', () => {
  assert.equal(toBody({ ...EMPTY, scene: '지어낸\n\n장면  하나' }).scene, '지어낸 장면 하나');
});

test('찾기 요청: 하루 한도, 끝난 요청, 잘못 적은 값을 서로 다르게 알린다', () => {
  assert.match(failText(429), /내일 다시/);
  assert.match(failText(404), /끝난 요청/);
  assert.match(failText(400), /https/);
  assert.match(failText(0), /잠시 뒤에/);
});
