import { useEffect, useRef, useState } from 'react';
import { loadNaverMaps, onRefused } from '@/shared/lib';
import type { NaverMap } from '@/shared/lib';
import { fitSpots } from '../lib/fitSpots';
import type { MapView, OpenMap } from './types';

/** box를 붙인 칸에 네이버 지도를 연다. 이용자가 동의한 뒤에만 쓴다. 다 열리기 전에는 open이 undefined다 */
export function useNaverMap({ center, zoom, fit, pad = 30, small }: MapView, onFail: () => void) {
  const box = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState<OpenMap>();

  useEffect(() => {
    let gone = false;
    let map: NaverMap | undefined;
    const fail = () => !gone && onFail();
    const stopRefused = onRefused(fail);
    const resize = new ResizeObserver(() => map?.autoResize());
    loadNaverMaps()
      .then((maps) => {
        if (gone) return;
        map = new maps.Map(box.current!, {
          center: new maps.LatLng(center.latitude, center.longitude),
          zoom,
          minZoom: 6,
          scaleControl: false,
          scrollWheel: !small,
        });
        if (fit && fit.length > 1) fitSpots({ map, maps }, fit, 15, pad);
        resize.observe(box.current!);
        setOpen({ map, maps });
      })
      .catch(fail);
    return () => {
      gone = true;
      stopRefused();
      resize.disconnect();
      try {
        map?.destroy();
      } catch {
        // 인증이 거절된 지도는 치우다가 오류를 낼 수 있다
      }
    };
    // 지도는 한 번만 만든다
  }, []);

  return { box, open };
}
