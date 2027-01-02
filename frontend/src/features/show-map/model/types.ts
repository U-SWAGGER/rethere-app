import type { NaverMap, NaverMaps, Spot } from '@/shared/lib';

export type OpenMap = { map: NaverMap; maps: NaverMaps };

/** 지도에서 처음 보여줄 것 */
export type MapView = {
  center: Spot;
  zoom: number;
  /** 둘 이상이면 모두 보이게 맞춘다 */
  fit?: Spot[];
  /** 맞출 때 가장자리에서 띄울 픽셀. 핀의 크기에 맞춘다 */
  pad?: number;
  /** 글 옆에 있는 지도. 휠을 굴리면 지도가 아니라 화면이 움직인다 */
  small?: boolean;
};
