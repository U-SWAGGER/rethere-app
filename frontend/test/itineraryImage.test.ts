// npm test로 돌린다. Node가 TypeScript를 바로 읽어서 시험 도구를 따로 설치하지 않는다
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { layout, wrap } from '../src/pages/trip/plan/model/itineraryImage.ts';

const upTo = (max: number) => (line: string) => line.length <= max;

test('줄 바꾸기: 띄어쓰기에서 바꾸고, 긴 낱말은 글자에서 바꾼다', () => {
  assert.deepEqual(wrap('가나 다라 마바', upTo(5)), ['가나 다라', '마바']);
  assert.deepEqual(wrap('가 나다라마바사', upTo(3)), ['가', '나다라', '마바사']);
  assert.deepEqual(wrap('가나다라 마', upTo(3)), ['가나다', '라 마']);
  assert.deepEqual(wrap('', upTo(3)), ['']);
});

test('줄 바꾸기: 여러 부호로 된 그림 글자를 쪼개지 않는다', () => {
  const family = '👨‍👩‍👧';
  assert.deepEqual(wrap(family + family, upTo(family.length)), [family, family]);
});

// 글자 하나의 폭을 글꼴의 크기로 본다. 진짜 글꼴보다 넓다
const measure = (text: string, font: string) => text.length * Number(/(\d+)px/.exec(font)![1]);

test('짧은 일정은 디자인과 같은 자리에 쓴다', () => {
  const days = [
    { date: '12월 20일', places: ['가 방파제', '나 책방'] },
    { date: '12월 21일', places: [] },
  ];
  const { lines, height } = layout({ title: '강릉 여행', period: '12월 20일 – 21일', days }, measure);
  assert.deepEqual(
    lines.map((l) => [l.text, l.y]),
    [
      ['강릉 여행', 150],
      ['12월 20일 – 21일', 210],
      ['1일  12월 20일', 320],
      ['가 방파제, 나 책방', 378],
      ['2일  12월 21일', 520],
      ['자유 시간', 578],
      ['Re:There', 756],
    ],
  );
  assert.equal(height, 820);
});

test('장소가 많고 이름이 길어도 빠지거나 넘치거나 겹치는 글자가 없다', () => {
  const places = Array.from({ length: 12 }, (_, i) => `${i}번째 ${'긴이름'.repeat(i * 2)}`);
  const days = Array.from({ length: 31 }, (_, i) => ({ date: `1월 ${i + 1}일`, places }));
  const title = '띄어쓰기없이아주길게적은스무글자여행이름';
  const { lines, height } = layout({ title, period: '1월 1일 – 31일', days }, measure);
  const letters = (text: string) => text.replace(/\s/g, '');
  assert.equal(
    letters(lines.map((l) => l.text).join('')),
    letters(title + '1월 1일 – 31일' + days.map((d, i) => `${i + 1}일${d.date}${places.join(',')}`).join('') + 'Re:There'),
  );
  lines.forEach((line, i) => {
    assert.ok(measure(line.text, line.font) <= 920, line.text);
    if (i) assert.ok(line.y - lines[i - 1].y >= 46);
  });
  assert.ok(height > lines[lines.length - 1].y);
});
