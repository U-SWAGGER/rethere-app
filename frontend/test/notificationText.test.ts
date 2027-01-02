import assert from 'node:assert/strict';
import { test } from 'node:test';
import { byDay, notificationText } from '../src/pages/notifications/model/notificationText.ts';

const base = { id: 1, targetId: 7, title: '지어낸 여행', logKey: 'made-up', note: null, path: null, actorName: '지어낸 회원', at: '', read: false };

test('알림: 종류마다 알맞은 화면으로 간다', () => {
  const to = (type: Parameters<typeof notificationText>[0]['type']) => notificationText({ ...base, type }).to;
  assert.equal(to('FRIEND_REQUEST'), '/friends');
  assert.equal(to('TRIP_INVITE'), '/trips/7/invite');
  assert.equal(to('TRIP_JOINED'), '/trips/7');
  assert.equal(to('TRIP_EDITED'), '/trips/7');
  assert.equal(to('TRIP_HANDED_OVER'), '/trips/7');
  assert.equal(to('EDIT_REQUESTED'), '/trips/7?tab=mem');
  assert.equal(to('EDIT_APPROVED'), '/trips/7');
  assert.equal(to('REVIEW_REQUEST'), '/logs/made-up');
  assert.equal(to('ANNIVERSARY'), '/works/7');
  assert.equal(to('REQUEST_DONE'), '/places/7');
  assert.equal(to('REQUEST_CLOSED'), '/me');
  assert.equal(to('NEWS_AGREED'), '/me');
});

test('알림: 새 소식은 (광고)를 앞에 적고 보낸 주소로 간다', () => {
  const news = { ...base, type: 'NEWS' as const, title: '지어낸 소식', note: '지어낸 설명', path: '/works/3' };
  assert.deepEqual(notificationText(news), { title: '(광고) 지어낸 소식', note: '지어낸 설명', to: '/works/3' });
});

test('알림: 자정을 넘기면 지난 알림이다', () => {
  const now = new Date(2027, 0, 14, 0, 5);
  const at = (minutes: number) => ({ at: new Date(now.getTime() - minutes * 60_000).toISOString() });
  const { today, past } = byDay([at(1), at(10)], now);
  assert.deepEqual([today.length, past.length], [1, 1]);
});
