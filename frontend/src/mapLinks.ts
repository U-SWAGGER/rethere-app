// 외부 지도를 여는 주소. 위치를 공개하는 장소에만 쓴다. 좌표가 없으면 이름으로 찾는다
export type MapTarget = {
  name: string;
  address: string | null;
  addressOld: boolean;
  latitude: number | null;
  longitude: number | null;
};

export function mapLinks(p: MapTarget): { label: string; href: string }[] {
  const name = encodeURIComponent(p.name);
  const at = p.latitude !== null && p.longitude !== null ? `${p.latitude},${p.longitude}` : null;
  return [
    {
      label: '카카오맵',
      // 이름, 위도, 경도를 쉼표로 나누므로 이름의 쉼표는 뺀다
      href: at
        ? `https://map.kakao.com/link/to/${encodeURIComponent(p.name.replaceAll(',', ' '))},${at}`
        : `https://map.kakao.com/link/search/${name}`,
    },
    {
      label: '네이버 지도',
      // PC 웹의 길찾기 주소는 공식 안내가 없어서 찾기 화면을 연다. 이름이 같은 다른 곳이 나오지 않게 주소로 찾는다
      href: `https://map.naver.com/p/search/${p.address && !p.addressOld ? encodeURIComponent(p.address) : name}`,
    },
    {
      label: '구글 지도',
      href: `https://www.google.com/maps/dir/?api=1&destination=${at ? encodeURIComponent(at) : name}`,
    },
  ];
}

/** 주차장의 위치를 카카오맵에서 연다 */
export const lotLink = (lot: { name: string; latitude: number; longitude: number }) =>
  `https://map.kakao.com/link/map/${encodeURIComponent(lot.name.replaceAll(',', ' '))},${lot.latitude},${lot.longitude}`;

/** 우리가 찾은 주차장이 없을 때 네이버 지도에서 찾는다 */
export const parkingSearch = (place: string) =>
  `https://map.naver.com/p/search/${encodeURIComponent(`${place} 주차장`)}`;
