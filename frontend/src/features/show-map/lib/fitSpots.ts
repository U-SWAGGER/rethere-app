import type { Spot } from '@/shared/lib';
import type { OpenMap } from '../model/types';

// 모두 보이게 지도를 맞춘다. 한 곳뿐이어도 maxZoom보다 크게 보지 않는다
export function fitSpots({ map, maps }: OpenMap, spots: Spot[], maxZoom: number, pad = 60) {
  const lats = spots.map((s) => s.latitude);
  const lngs = spots.map((s) => s.longitude);
  map.fitBounds(
    new maps.LatLngBounds(
      new maps.LatLng(Math.min(...lats), Math.min(...lngs)),
      new maps.LatLng(Math.max(...lats), Math.max(...lngs)),
    ),
    { top: pad, right: pad, bottom: pad, left: pad, maxZoom },
  );
}
