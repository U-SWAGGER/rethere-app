import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { CHANNELS, channelOf } from '../src/shared/config/channels.ts';

test('정해 둔 꼬리표만 채널로 바꾼다', () => {
  assert.equal(channelOf('threads'), 'THREADS');
  assert.equal(channelOf('story'), 'STORY');
  assert.equal(channelOf('THREADS'), undefined);
  assert.equal(channelOf('지어낸 채널'), undefined);
  assert.equal(channelOf(''), undefined);
  assert.equal(channelOf(null), undefined);
});

test('채널의 이름은 서버의 Channel.java와 같다', () => {
  const path = '../../backend/src/main/java/com/rethere/user/Channel.java';
  const java = readFileSync(new URL(path, import.meta.url), 'utf8').match(/enum Channel \{([^;]+);/)![1];
  assert.deepEqual(java.split(',').map((name) => name.trim()), Object.keys(CHANNELS));
});
