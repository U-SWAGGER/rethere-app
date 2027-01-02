import type { Channel } from '@/shared/config';

const KEY = 'channel';

// 로그인 회사에 다녀오면 화면이 새로 열리므로, 들어온 채널을 가입할 때까지 이 탭에 적어 둔다 (#266).
// 처리방침의 "브라우저에 남기는 것"에 적었다. 저장소를 막은 브라우저에서는 모르는 채로 둔다
export function rememberChannel(channel: Channel) {
  try {
    sessionStorage.setItem(KEY, channel);
  } catch {
    // 세지 못할 뿐이다
  }
}

export function savedChannel() {
  try {
    return sessionStorage.getItem(KEY) ?? undefined;
  } catch {
    return undefined;
  }
}

export function forgetChannel() {
  try {
    sessionStorage.removeItem(KEY);
  } catch {
    // 적어 둔 것도 없다
  }
}
