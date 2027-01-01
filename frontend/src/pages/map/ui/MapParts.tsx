import { useEffect } from 'react';
import type { OpenMap } from '@/features/show-map';
import type { Spot } from '@/shared/lib';
import styles from './MapView.module.css';

// 지도가 열리고 닫힌 것을 목록에 알린다
export function Ready({ open, onChange }: { open: OpenMap; onChange: (open?: OpenMap) => void }) {
  useEffect(() => {
    onChange(open);
    return () => onChange(undefined);
  }, [open]);
  return null;
}

// 지금 있는 곳의 표시. 누를 수 없다
export function MyMark({ open: { map, maps }, here }: { open: OpenMap; here: Spot }) {
  useEffect(() => {
    const el = document.createElement('div');
    el.className = styles.me;
    el.role = 'img';
    el.setAttribute('aria-label', '지금 있는 곳');
    const marker = new maps.Marker({
      map,
      position: new maps.LatLng(here.latitude, here.longitude),
      icon: { content: el },
      title: '지금 있는 곳',
      clickable: false,
    });
    // 촬영지 핀을 가리지 않는다
    marker.setZIndex(0);
    return () => marker.setMap(null);
  }, [here]);
  return null;
}
