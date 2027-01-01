import assert from 'node:assert/strict';
import { test } from 'node:test';
import { accessText, can, sourcesOf } from '../src/pages/place/model/placeView.ts';

const place = { addable: true, locationOpen: true, visitState: 'OPEN' } as const;

test('없어진 곳에는 담기, 길찾기, 리뷰가 없다', () => {
  assert.deepEqual(can(place), { add: true, visit: true });
  assert.deepEqual(can({ ...place, visitState: 'GONE' }), { add: false, visit: false });
});

test('위치를 공개하지 않는 곳에는 길찾기, 주차장, 리뷰가 없다. 담을 수 있는지는 서버가 정한다', () => {
  assert.deepEqual(can({ ...place, locationOpen: false }), { add: true, visit: false });
  assert.deepEqual(can({ ...place, locationOpen: false, addable: false }), { add: false, visit: false });
});

test('출입을 모르면 확인 중이다', () => {
  assert.equal(accessText({ existence: '있음', access: '모름', business: '모름', lastCheckedOn: null }), '확인 중');
  assert.equal(accessText({ existence: '있음', access: '통제', business: '모름', lastCheckedOn: null }), '통제');
});

test('근거: 작품이 여러 편이면 작품 이름을 적고, 비공식이라고 적지 않는다', () => {
  const a = { title: '지어낸 작품', sources: [{ type: '비공식', publishedOn: null, url: 'https://example.com/a' }] };
  const b = { title: '다른 작품', sources: [{ type: '공식', publishedOn: '2016-12-02', url: 'https://example.com/b' }] };
  assert.deepEqual(sourcesOf([a]), [{ url: 'https://example.com/a', label: '촬영지 근거', text: '그 밖의 자료' }]);
  assert.deepEqual(sourcesOf([a, b]), [
    { url: 'https://example.com/a', label: '지어낸 작품', text: '그 밖의 자료' },
    { url: 'https://example.com/b', label: '다른 작품', text: '공식 자료 · 2016-12-02' },
  ]);
});
