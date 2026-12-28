// 카카오톡으로 공유하기. 단추를 눌렀을 때만 카카오의 파일을 불러온다. 그전에는 카카오에 아무것도 전달하지 않는다

import type { KakaoMessage } from './message';

// 쓰는 것만 적은 타입
type Kakao = {
  init(key: string): void;
  Share: { sendDefault(message: object): void };
};

declare global {
  interface Window {
    Kakao?: Kakao;
  }
}

const KEY = import.meta.env.VITE_KAKAO_JAVASCRIPT_KEY as string | undefined;

/** 키가 없으면 단추를 보이지 않는다 */
export const canShareKakao = Boolean(KEY);

let loading: Promise<Kakao> | undefined;

function load(): Promise<Kakao> {
  loading ??= new Promise<Kakao>((resolve, reject) => {
    const script = document.createElement('script');
    script.onload = () => {
      window.Kakao!.init(KEY!);
      resolve(window.Kakao!);
    };
    script.onerror = () => {
      // 다시 누르면 처음부터 불러온다
      loading = undefined;
      script.remove();
      reject(new Error('카카오 SDK를 불러오지 못했다'));
    };
    // 버전을 바꾸면 integrity도 카카오 디벨로퍼스의 다운로드 화면에 있는 값으로 바꾼다
    script.src = 'https://t1.kakaocdn.net/kakao_js_sdk/2.8.5/kakao.min.js';
    script.integrity = 'sha384-v6JKY3z4FUkWq21oZDHZe74YvuPk/WUrVLrDHTBojHXClOSa3iXy7sCXPY1jkFbj';
    script.crossOrigin = 'anonymous';
    document.head.append(script);
  });
  return loading;
}

/**
 * 받을 사람을 고르는 카카오의 창을 연다. PC는 새 창, 휴대폰은 카카오톡이다. 보냈는지는 알 수 없다.
 * 불러오는 데 오래 걸려 브라우저가 새 창을 막을 때면 열지 않고 false를 준다. 다시 누르면 바로 열린다.
 */
export async function shareKakao({ text, path, button }: KakaoMessage): Promise<boolean> {
  const kakao = await load();
  if (navigator.userActivation && !navigator.userActivation.isActive) return false;
  const url = location.origin + path;
  kakao.Share.sendDefault({ objectType: 'text', text, link: { mobileWebUrl: url, webUrl: url }, buttonTitle: button });
  return true;
}

/** 카카오톡을 연다. 열지 못했으면 화면에 보여줄 글을 준다. instead는 대신 할 수 있는 것이다 */
export async function openKakao(message: KakaoMessage, instead: string): Promise<string | undefined> {
  try {
    return (await shareKakao(message)) ? undefined : '준비하는 데 시간이 걸렸어요. 한 번 더 눌러 주세요.';
  } catch {
    return `카카오톡을 열지 못했어요. ${instead}`;
  }
}
