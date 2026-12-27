import { useEffect, useRef } from 'react';
import type { MapPin } from '../api';
import type { NaverMarker } from '../naverMap';
import { stateText } from '../visitState';
import type { OpenMap } from './MapBox';

type Props = { open: OpenMap; pins: MapPin[]; selected?: number; onSelect: (placeId: number) => void };
type Shown = { marker: NaverMarker; button: HTMLButtonElement };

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
      const button = document.createElement('button');
      button.className = 'pin';
      button.setAttribute('aria-label', `${p.name}, ${stateText(p)}`);
      const name = document.createElement('span');
      name.textContent = p.name;
      button.append(name);
      const marker = new maps.Marker({
        map,
        position: new maps.LatLng(p.latitude, p.longitude),
        icon: { content: button },
        title: p.name,
      });
      const pick = () => onSelect(p.placeId);
      maps.Event.addListener(marker, 'click', pick);
      // 키보드로 누른 클릭에는 마우스 자리가 없어서 지도 안에서 오류가 난다. 클릭이 되기 전에 여기서 끝낸다
      button.addEventListener('keydown', (e) => {
        if (e.key !== 'Enter' && e.key !== ' ') return;
        e.preventDefault();
        e.stopPropagation();
        pick();
      });
      now.set(p.placeId, { marker, button });
    }
    for (const [id, { marker, button }] of now) {
      button.setAttribute('aria-pressed', String(id === selected));
      marker.setZIndex(id === selected ? 2 : 1);
    }
  }, [pins, selected]);

  return null;
}
