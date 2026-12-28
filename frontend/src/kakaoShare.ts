// 카카오톡으로 공유하기. 단추를 눌렀을 때만 카카오의 파일을 불러온다. 그전에는 카카오에 아무것도 전달하지 않는다

/** 글은 200자까지다. path는 우리 사이트의 주소이고, 글과 단추를 누르면 열린다 */
type Message = { text: string; path: string; button: string };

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
export async function shareKakao({ text, path, button }: Message): Promise<boolean> {
  const kakao = await load();
  if (navigator.userActivation && !navigator.userActivation.isActive) return false;
  const url = location.origin + path;
  kakao.Share.sendDefault({ objectType: 'text', text, link: { mobileWebUrl: url, webUrl: url }, buttonTitle: button });
  return true;
}
