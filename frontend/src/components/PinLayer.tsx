import { useEffect, useRef } from 'react';
import type { MapPin } from '../api';
import type { NaverMarker } from '@/shared/lib';
import { stateText } from '../visitState';
import type { OpenMap } from './MapBox';

export type Pin = Pick<MapPin, 'placeId' | 'name' | 'latitude' | 'longitude' | 'visitState' | 'access'>;
/** onSelect가 없으면 누를 수 없는 핀이다 */
type Props = { open: OpenMap; pins: Pin[]; selected?: number; onSelect?: (placeId: number) => void };
type Shown = { marker: NaverMarker; el: HTMLElement };

/** 마우스, 손가락, 키보드로 누른 것을 모두 받는다 */
export function onPress({ maps }: OpenMap, marker: NaverMarker, el: HTMLElement, run: () => void) {
  maps.Event.addListener(marker, 'click', run);
  // 키보드로 누른 클릭에는 마우스 자리가 없어서 지도 안에서 오류가 난다. 클릭이 되기 전에 여기서 끝낸다
  el.addEventListener('keydown', (e) => {
    if (e.key !== 'Enter' && e.key !== ' ') return;
    e.preventDefault();
    e.stopPropagation();
    run();
  });
}

// 핀을 지도에 찍는다. 지도를 움직여도 남아 있는 핀은 다시 만들지 않는다
export default function PinLayer({ open: { map, maps }, pins, selected, onSelect }: Props) {
  const shown = useRef(new Map<number, Shown>());

  useEffect(() => {
    const now = shown.current;
    const ids = new Set(pins.map((p) => p.placeId));
    for (const [id, { marker }] of now) {
      if (ids.has(id)) continue;
      marker.setMap(null);
      now.delete(id);
    }
    for (const p of pins) {
      if (now.has(p.placeId)) continue;
      const el: HTMLElement = document.createElement(onSelect ? 'button' : 'div');
      el.className = 'pin';
      if (!onSelect) el.role = 'img';
      el.setAttribute('aria-label', `${p.name}, ${stateText(p)}`);
      const name = document.createElement('span');
      name.textContent = p.name;
      el.append(name);
      const marker = new maps.Marker({
        map,
        position: new maps.LatLng(p.latitude, p.longitude),
        icon: { content: el },
        title: p.name,
      });
      now.set(p.placeId, { marker, el });
      if (!onSelect) continue;
      onPress({ map, maps }, marker, el, () => onSelect(p.placeId));
    }
    for (const [id, { marker, el }] of now) {
      if (onSelect) el.setAttribute('aria-pressed', String(id === selected));
      el.dataset.on = String(id === selected);
      marker.setZIndex(id === selected ? 2 : 1);
    }
  }, [pins, selected]);

  return null;
}
