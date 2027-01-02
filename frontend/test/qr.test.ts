import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { test } from 'node:test';
import { qr } from '../src/pages/trip/pamphlet/model/qr.ts';

test('QR의 칸이 다른 프로그램(qrcode-terminal)이 만든 것과 같다', () => {
  const print = (text: string) =>
    createHash('sha256').update(qr(text)!.flat().map(Number).join('')).digest('hex').slice(0, 16);
  assert.equal(print('https://rethere.example/trips/7'), '28bcf90636f523b1');
  assert.equal(print('x'.repeat(78)), 'c39873ccd15e9985');
});

test('담을 수 없이 긴 주소는 만들지 않는다', () => {
  assert.equal(qr('x'.repeat(79)), null);
});
