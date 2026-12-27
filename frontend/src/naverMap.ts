// 네이버 지도를 불러온다. 이용자가 동의한 뒤에만 부른다. 부르는 순간 이용 정보가 네이버에 전달된다
// 지도에서 받은 주소와 좌표를 저장하거나 서버로 보내지 않는다

// 쓰는 것만 적은 타입
type LatLng = { lat(): number; lng(): number };
export type NaverMap = {
  getBounds(): { getSW(): LatLng; getNE(): LatLng };
  getZoom(): number;
  setZoom(zoom: number, effect?: boolean): void;
  fitBounds(bounds: object, options?: object): void;
  morph(center: LatLng, zoom: number): void;
  autoResize(): void;
  destroy(): void;
};
export type NaverMarker = { setMap(map: NaverMap | null): void; setZIndex(z: number): void };
export type NaverMaps = {
  Map: new (el: HTMLElement, options: object) => NaverMap;
  LatLng: new (lat: number, lng: number) => LatLng;
  LatLngBounds: new (sw: LatLng, ne: LatLng) => object;
  Marker: new (options: object) => NaverMarker;
  Polyline: new (options: object) => { setMap(map: NaverMap | null): void };
  Event: {
    addListener(target: object, name: string, run: () => void): object;
    removeListener(listener: object): void;
  };
};

declare global {
  interface Window {
    naver?: { maps: NaverMaps };
    navermap_authFailure?: () => void;
  }
}

const KEY = import.meta.env.VITE_NAVER_MAP_CLIENT_ID as string | undefined;

let loading: Promise<NaverMaps> | undefined;
const refused = new Set<() => void>();

// 키가 틀리거나 허용하지 않은 주소면 네이버가 이것을 부른다. 지도를 다 불러온 뒤에 올 수도 있다
export function onRefused(run: () => void) {
  refused.add(run);
  return () => void refused.delete(run);
}

export function loadNaverMaps(): Promise<NaverMaps> {
  loading ??= new Promise<NaverMaps>((resolve, reject) => {
    if (!KEY) return reject(new Error('VITE_NAVER_MAP_CLIENT_ID가 없다'));
    const script = document.createElement('script');
    const fail = () => {
      // 다시 누르면 처음부터 불러온다
      loading = undefined;
      delete window.naver;
      script.remove();
      reject(new Error('네이버 지도를 불러오지 못했다'));
    };
    window.navermap_authFailure = () => {
      fail();
      refused.forEach((run) => run());
    };
    script.onload = () => (window.naver?.maps ? resolve(window.naver.maps) : fail());
    script.onerror = fail;
    script.src = `https://oapi.map.naver.com/openapi/v3/maps.js?ncpKeyId=${encodeURIComponent(KEY)}`;
    document.head.append(script);
  });
  return loading;
}
