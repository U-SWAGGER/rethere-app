// 외부 지도를 여는 주소. 위치를 공개하는 장소에만 쓴다. 좌표가 없으면 이름으로 찾는다
export type MapTarget = {
  name: string;
  address: string | null;
  addressOld: boolean;
  latitude: number | null;
  longitude: number | null;
};

export type Phone = 'android' | 'ios';
// fallback은 앱이 없을 때 갈 곳이다. 아이폰은 브라우저가 대신 보내 주지 않아서 openApp이 보낸다
export type MapLink = { label: string; href: string; fallback?: string };

/** 휴대폰이 아니면 undefined다. 아이패드는 PC로 알리는 일이 많아서 그때는 PC와 같다 */
export function phoneOf(userAgent: string): Phone | undefined {
  if (/Android/i.test(userAgent)) return 'android';
  if (/iPhone|iPad|iPod/i.test(userAgent)) return 'ios';
}

/**
 * 네이버 지도 앱의 대중교통 길찾기. 출발지를 적지 않으면 앱이 지금 위치를 쓴다. 도착지의 좌표와 appname(우리 주소)은 꼭 있어야 한다.
 * https://guide.ncloud-docs.com/docs/application-maps-url-scheme-vpc
 */
function naverApp(phone: Phone, name: string, at: string[], site: string, fallback: string) {
  const route = `route/public?dlat=${at[0]}&dlng=${at[1]}&dname=${name}&appname=${encodeURIComponent(site)}`;
  if (phone === 'ios') return `nmap://${route}`;
  return (
    `intent://${route}#Intent;scheme=nmap;action=android.intent.action.VIEW;category=android.intent.category.BROWSABLE;` +
    `package=com.nhn.android.nmap;S.browser_fallback_url=${encodeURIComponent(fallback)};end`
  );
}

/** phone과 site(우리 주소)는 네이버 지도 앱을 열 때만 쓴다 */
export function mapLinks(p: MapTarget, phone?: Phone, site = ''): MapLink[] {
  const name = encodeURIComponent(p.name);
  const at = p.latitude !== null && p.longitude !== null ? `${p.latitude},${p.longitude}` : null;
  // PC 웹의 길찾기 주소는 공식 안내가 없어서 찾기 화면을 연다. 이름이 같은 다른 곳이 나오지 않게 주소로 찾는다
  const naver = `https://map.naver.com/p/search/${p.address && !p.addressOld ? encodeURIComponent(p.address) : name}`;
  // 구글 지도는 좌표만 받으면 이름 대신 플러스 코드(8Q8C… 같은 글자)를 보여 준다. 이름을 함께 적으면 비슷한 이름의 다른 가게로 가는 곳이 있어서 주소만 적는다
  const google = p.address && !p.addressOld ? p.address : (at ?? p.name);
  return [
    {
      label: '카카오맵',
      // 이름, 위도, 경도를 쉼표로 나누므로 이름의 쉼표는 뺀다
      href: at
        ? `https://map.kakao.com/link/to/${encodeURIComponent(p.name.replaceAll(',', ' '))},${at}`
        : `https://map.kakao.com/link/search/${name}`,
    },
    phone && at
      ? { label: '네이버 지도', href: naverApp(phone, name, at.split(','), site, naver), fallback: naver }
      : { label: '네이버 지도', href: naver },
    {
      label: '구글 지도',
      href: `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(google)}`,
    },
  ];
}

/** 아이폰에서 앱을 연다. 앱이 열리면 이 화면이 가려지므로, 가려지지 않았으면 앱이 없는 것으로 보고 fallback으로 보낸다 */
export function openApp(href: string, fallback: string) {
  const timer = setTimeout(() => {
    stop();
    window.location.href = fallback;
  }, 2_000);
  const hidden = () => document.hidden && stop();
  const stop = () => {
    clearTimeout(timer);
    document.removeEventListener('visibilitychange', hidden);
    window.removeEventListener('pagehide', stop);
  };
  document.addEventListener('visibilitychange', hidden);
  window.addEventListener('pagehide', stop);
  window.location.href = href;
}

/** 주차장의 위치를 카카오맵에서 연다 */
export const lotLink = (lot: { name: string; latitude: number; longitude: number }) =>
  `https://map.kakao.com/link/map/${encodeURIComponent(lot.name.replaceAll(',', ' '))},${lot.latitude},${lot.longitude}`;

/** 우리가 찾은 주차장이 없을 때 네이버 지도에서 찾는다 */
export const parkingSearch = (place: string) =>
  `https://map.naver.com/p/search/${encodeURIComponent(`${place} 주차장`)}`;
